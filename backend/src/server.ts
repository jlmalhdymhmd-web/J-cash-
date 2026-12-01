/**
 * J-CASH Sudan E-Wallet — Production Backend API Reference (Node.js + TypeScript + PostgreSQL)
 * Features: Argon2id password hashing, JWT authentication, unique Wallet ID generation,
 * ACID Atomic Transfers (SELECT ... FOR UPDATE), Idempotency Keys, Fee Calculation, and Double-Entry Ledger.
 */
import express, { Request, Response, NextFunction } from "express";
import { Pool, PoolClient } from "pg";
import argon2 from "argon2";
import jwt from "jsonwebtoken";
import crypto from "crypto";

const app = express();
app.use(express.json());

const pool = new Pool({ connectionString: process.env.DATABASE_URL });
const JWT_SECRET = process.env.JWT_SECRET || crypto.randomBytes(32).toString("hex");

interface AuthedRequest extends Request {
  user?: { uid: string; role: string };
}

function generateWalletNumber(): string {
  const n1 = crypto.randomInt(1000, 9999);
  const n2 = crypto.randomInt(1000, 9999);
  return `JC-SD-${n1}-${n2}`;
}

function generateReference(prefix = "JC"): string {
  const ts = Date.now().toString().slice(-6);
  const rand = crypto.randomInt(100000, 999999);
  return `${prefix}${ts}${rand}`;
}

function calculateFeeCents(amountCents: bigint, feeBps: number, minFeeCents: bigint): bigint {
  if (amountCents <= 0n || feeBps <= 0) return 0n;
  const computed = (amountCents * BigInt(feeBps)) / 10000n;
  return computed > minFeeCents ? computed : minFeeCents;
}

function requireAuth(req: AuthedRequest, res: Response, next: NextFunction) {
  const header = req.headers.authorization;
  if (!header?.startsWith("Bearer ")) return res.status(401).json({ error: "UNAUTHORIZED" });
  try {
    const payload = jwt.verify(header.slice(7), JWT_SECRET) as { uid: string; role: string };
    req.user = payload;
    next();
  } catch {
    return res.status(401).json({ error: "INVALID_TOKEN" });
  }
}

// POST /auth/register — Registers user with Argon2id & creates unique Wallet + Sandbox Grant Atomically
app.post("/auth/register", async (req: Request, res: Response) => {
  const { fullName, phone, email, password, pin } = req.body;
  if (!fullName || !phone || !password) {
    return res.status(400).json({ error: "MISSING_REQUIRED_FIELDS" });
  }

  const client: PoolClient = await pool.connect();
  try {
    await client.query("BEGIN");

    const passwordHash = await argon2.hash(password, { type: argon2.argon2id });
    const pinHash = pin ? await argon2.hash(pin, { type: argon2.argon2id }) : null;

    const userRes = await client.query(
      `INSERT INTO users (full_name, phone, email, password_hash, pin_hash, role, sandbox_mode)
       VALUES ($1, $2, $3, $4, $5, 'CUSTOMER', TRUE)
       RETURNING id, full_name, phone, role, created_at`,
      [fullName, phone, email || null, passwordHash, pinHash]
    );
    const user = userRes.rows[0];

    const walletNumber = generateWalletNumber();
    const initialSandboxGrantCents = 2500000n; // 25,000.00 SDG virtual sandbox grant
    const walletRes = await client.query(
      `INSERT INTO wallets (wallet_number, user_id, owner_name, available_balance_cents, currency, status, sandbox_mode)
       VALUES ($1, $2, $3, $4, 'SDG', 'ACTIVE', TRUE)
       RETURNING id, wallet_number, available_balance_cents, currency, status, created_at`,
      [walletNumber, user.id, user.full_name, initialSandboxGrantCents.toString()]
    );
    const wallet = walletRes.rows[0];

    await client.query(
      `INSERT INTO audit_logs (user_id, actor_uid, action, resource_type, resource_id, details)
       VALUES ($1, $1, 'USER_AND_WALLET_CREATED', 'wallet', $2, $3)`,
      [user.id, wallet.id, `Created unique wallet ${walletNumber}`]
    );

    await client.query("COMMIT");
    const token = jwt.sign({ uid: user.id, role: user.role }, JWT_SECRET, { expiresIn: "12h" });
    return res.status(201).json({ user, wallet, token });
  } catch (err: any) {
    await client.query("ROLLBACK");
    if (err.code === "23505") return res.status(409).json({ error: "ACCOUNT_ALREADY_EXISTS" });
    return res.status(500).json({ error: "REGISTRATION_FAILED" });
  } finally {
    client.release();
  }
});

// POST /auth/login — Verifies Argon2id password with brute-force lockout protection
app.post("/auth/login", async (req: Request, res: Response) => {
  const { phone, password } = req.body;
  const userRes = await pool.query(`SELECT * FROM users WHERE phone = $1`, [phone]);
  const user = userRes.rows[0];
  if (!user) return res.status(401).json({ error: "INVALID_CREDENTIALS" });
  if (user.locked_until && new Date(user.locked_until) > new Date()) {
    return res.status(423).json({ error: "ACCOUNT_LOCKED_TOO_MANY_ATTEMPTS" });
  }
  const ok = await argon2.verify(user.password_hash, password);
  if (!ok) {
    await pool.query(
      `UPDATE users SET failed_logins = failed_logins + 1,
       locked_until = CASE WHEN failed_logins + 1 >= 5 THEN NOW() + INTERVAL '15 minutes' ELSE NULL END
       WHERE id = $1`,
      [user.id]
    );
    return res.status(401).json({ error: "INVALID_CREDENTIALS" });
  }
  await pool.query(`UPDATE users SET failed_logins = 0, locked_until = NULL WHERE id = $1`, [user.id]);
  const token = jwt.sign({ uid: user.id, role: user.role }, JWT_SECRET, { expiresIn: "12h" });
  return res.json({ token, uid: user.id, role: user.role });
});

// POST /wallet/transfer — Atomic Double-Entry P2P Transfer with Row Locking & Idempotency
app.post("/wallet/transfer", requireAuth, async (req: AuthedRequest, res: Response) => {
  const senderUid = req.user!.uid;
  const { receiverIdentifier, amountCents: rawAmount, idempotencyKey, note } = req.body;
  if (!receiverIdentifier || !rawAmount || !idempotencyKey) {
    return res.status(400).json({ error: "MISSING_TRANSFER_PARAMETERS" });
  }

  const amountCents = BigInt(rawAmount);
  if (amountCents <= 0n) return res.status(400).json({ error: "INVALID_AMOUNT" });

  const client = await pool.connect();
  try {
    await client.query("BEGIN");

    // 1. Idempotency Check (prevents duplicate execution on retry/double-tap)
    const existingTx = await client.query(
      `SELECT * FROM transactions WHERE sender_uid = $1 AND idempotency_key = $2`,
      [senderUid, idempotencyKey]
    );
    if (existingTx.rows.length > 0) {
      await client.query("COMMIT");
      return res.status(200).json({ idempotentReplay: true, transaction: existingTx.rows[0] });
    }

    // 2. Resolve Receiver Wallet by Wallet Number or Phone
    const receiverRes = await client.query(
      `SELECT w.id, w.user_id, w.status FROM wallets w
       JOIN users u ON u.id = w.user_id
       WHERE w.wallet_number = $1 OR u.phone = $1`,
      [receiverIdentifier]
    );
    if (receiverRes.rows.length === 0) {
      await client.query("ROLLBACK");
      return res.status(404).json({ error: "RECEIVER_WALLET_NOT_FOUND" });
    }
    const receiverWallet = receiverRes.rows[0];
    if (receiverWallet.user_id === senderUid) {
      await client.query("ROLLBACK");
      return res.status(400).json({ error: "SELF_TRANSFER_PROHIBITED" });
    }

    // 3. Deadlock-safe Ordered Row Locks on Sender & Receiver Wallets
    const senderWalletRes = await client.query(
      `SELECT id, available_balance_cents, status FROM wallets WHERE user_id = $1`,
      [senderUid]
    );
    const senderWalletId = senderWalletRes.rows[0]?.id;
    const lockedIds = [senderWalletId, receiverWallet.id].sort();
    await client.query(`SELECT id FROM wallets WHERE id = ANY($1::uuid[]) ORDER BY id FOR UPDATE`, [lockedIds]);

    const freshSender = (await client.query(`SELECT * FROM wallets WHERE id = $1`, [senderWalletId])).rows[0];
    if (freshSender.status !== "ACTIVE" || receiverWallet.status !== "ACTIVE") {
      await client.query("ROLLBACK");
      return res.status(403).json({ error: "WALLET_NOT_ACTIVE" });
    }

    // 4. Fee Calculation (1% = 100 bps, minimum 5.00 SDG = 500 cents)
    const feeCents = calculateFeeCents(amountCents, 100, 500n);
    const totalDebitCents = amountCents + feeCents;
    if (BigInt(freshSender.available_balance_cents) < totalDebitCents) {
      await client.query("ROLLBACK");
      return res.status(402).json({ error: "INSUFFICIENT_BALANCE" });
    }

    // 5. Atomic Balance Mutation
    await client.query(
      `UPDATE wallets SET available_balance_cents = available_balance_cents - $1, updated_at = NOW() WHERE id = $2`,
      [totalDebitCents.toString(), senderWalletId]
    );
    await client.query(
      `UPDATE wallets SET available_balance_cents = available_balance_cents + $1, updated_at = NOW() WHERE id = $2`,
      [amountCents.toString(), receiverWallet.id]
    );

    // 6. Transaction Record
    const ref = generateReference("JC");
    const txRes = await client.query(
      `INSERT INTO transactions (reference_number, idempotency_key, sender_uid, sender_wallet_id, receiver_uid, receiver_wallet_id, tx_type, source, amount_cents, fee_cents, total_debit_cents, status, note)
       VALUES ($1, $2, $3, $4, $5, $6, 'P2P_WALLET', 'JCASH_API', $7, $8, $9, 'SUCCESS', $10)
       RETURNING *`,
      [ref, idempotencyKey, senderUid, senderWalletId, receiverWallet.user_id, receiverWallet.id, amountCents.toString(), feeCents.toString(), totalDebitCents.toString(), note || null]
    );
    const tx = txRes.rows[0];

    // 7. Double-Entry Ledger (DEBIT total == CREDIT receiver + CREDIT fee)
    await client.query(
      `INSERT INTO ledger_entries (tx_id, reference_number, wallet_id, user_id, entry_type, account_category, amount_cents, description)
       VALUES
       ($1, $2, $3, $4, 'DEBIT', 'USER_WALLET', $5, 'P2P Outgoing Transfer + Fee'),
       ($1, $2, $6, $7, 'CREDIT', 'USER_WALLET', $8, 'P2P Incoming Transfer'),
       ($1, $2, NULL, NULL, 'CREDIT', 'FEE_REVENUE', $9, 'Platform Transfer Fee')`,
      [tx.id, ref, senderWalletId, senderUid, totalDebitCents.toString(), receiverWallet.id, receiverWallet.user_id, amountCents.toString(), feeCents.toString()]
    );

    await client.query("COMMIT");
    return res.status(201).json({ transaction: tx });
  } catch (err) {
    await client.query("ROLLBACK");
    return res.status(500).json({ error: "TRANSFER_FAILED" });
  } finally {
    client.release();
  }
});

// GET /wallet/balance & GET /wallet/transactions
app.get("/wallet/balance", requireAuth, async (req: AuthedRequest, res: Response) => {
  const wallet = await pool.query(`SELECT * FROM wallets WHERE user_id = $1`, [req.user!.uid]);
  return res.json(wallet.rows[0] || null);
});

app.get("/wallet/transactions", requireAuth, async (req: AuthedRequest, res: Response) => {
  const txs = await pool.query(
    `SELECT * FROM transactions WHERE sender_uid = $1 OR receiver_uid = $1 ORDER BY created_at DESC LIMIT 50`,
    [req.user!.uid]
  );
  return res.json(txs.rows);
});

export default app;
