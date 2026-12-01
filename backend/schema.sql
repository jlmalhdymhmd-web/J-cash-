-- J-CASH Sudan E-Wallet — Production PostgreSQL Schema (Double-Entry Ledger)
-- Designed for PostgreSQL 15+ with strict ACID guarantees, Argon2id credentials, and Idempotency.

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- 1. USERS
CREATE TABLE users (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    full_name       VARCHAR(120) NOT NULL,
    phone           VARCHAR(20) NOT NULL UNIQUE, -- Normalized +249XXXXXXXXX
    email           VARCHAR(160) UNIQUE,
    password_hash   TEXT NOT NULL,               -- Argon2id hash (never plaintext)
    pin_hash        TEXT,                        -- Argon2id / salted SHA-256 hash of 4-digit PIN
    role            VARCHAR(24) NOT NULL DEFAULT 'CUSTOMER'
                    CHECK (role IN ('CUSTOMER', 'AGENT', 'MERCHANT', 'ADMIN', 'ACCOUNTANT', 'SUPPORT')),
    kyc_status      VARCHAR(20) NOT NULL DEFAULT 'UNVERIFIED'
                    CHECK (kyc_status IN ('UNVERIFIED', 'PENDING', 'VERIFIED', 'REJECTED')),
    account_status  VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
                    CHECK (account_status IN ('ACTIVE', 'SUSPENDED')),
    phone_verified  BOOLEAN NOT NULL DEFAULT FALSE,
    sandbox_mode    BOOLEAN NOT NULL DEFAULT TRUE,
    failed_logins   INT NOT NULL DEFAULT 0,
    locked_until    TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 2. WALLETS (Stored in minor units: 1 SDG = 100 Qirsh/Cents to avoid float rounding)
CREATE TABLE wallets (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    wallet_number           VARCHAR(24) NOT NULL UNIQUE, -- e.g., JC-SD-4829-1934
    user_id                 UUID NOT NULL UNIQUE REFERENCES users(id) ON DELETE RESTRICT,
    owner_name              VARCHAR(120) NOT NULL,
    available_balance_cents BIGINT NOT NULL DEFAULT 0 CHECK (available_balance_cents >= 0),
    pending_balance_cents   BIGINT NOT NULL DEFAULT 0 CHECK (pending_balance_cents >= 0),
    currency                CHAR(3) NOT NULL DEFAULT 'SDG' CHECK (currency = 'SDG'),
    status                  VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
                            CHECK (status IN ('ACTIVE', 'FROZEN', 'SUSPENDED')),
    sandbox_mode            BOOLEAN NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 3. TRANSACTIONS (Atomic financial records with Idempotency Keys)
CREATE TABLE transactions (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    reference_number    VARCHAR(40) NOT NULL UNIQUE,
    idempotency_key     VARCHAR(128) NOT NULL,
    sender_uid          UUID NOT NULL REFERENCES users(id),
    sender_wallet_id    UUID NOT NULL REFERENCES wallets(id),
    receiver_uid        UUID NOT NULL REFERENCES users(id),
    receiver_wallet_id  UUID NOT NULL REFERENCES wallets(id),
    tx_type             VARCHAR(32) NOT NULL
                        CHECK (tx_type IN ('P2P_PHONE', 'P2P_WALLET', 'BANK_TRANSFER', 'PROVIDER_TRANSFER', 'DEPOSIT', 'WITHDRAWAL', 'TELECOM_RECHARGE', 'MERCHANT_PAYMENT', 'BILL_PAYMENT', 'AGENT_COMMISSION')),
    source              VARCHAR(64) NOT NULL,
    amount_cents        BIGINT NOT NULL CHECK (amount_cents > 0),
    fee_cents           BIGINT NOT NULL DEFAULT 0 CHECK (fee_cents >= 0),
    total_debit_cents   BIGINT NOT NULL CHECK (total_debit_cents >= amount_cents),
    status              VARCHAR(20) NOT NULL DEFAULT 'PENDING'
                        CHECK (status IN ('PENDING', 'SUCCESS', 'REJECTED', 'CANCELLED', 'REFUNDED')),
    note                VARCHAR(240),
    sandbox_mode        BOOLEAN NOT NULL DEFAULT TRUE,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (sender_uid, idempotency_key)
);

-- 4. DOUBLE-ENTRY LEDGER (Append-only immutable accounting journal)
-- Every balanced transfer produces DEBIT(sender, amount+fee) == CREDIT(receiver, amount) + CREDIT(fee_revenue, fee).
CREATE TABLE ledger_entries (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tx_id            UUID NOT NULL REFERENCES transactions(id) ON DELETE RESTRICT,
    reference_number VARCHAR(40) NOT NULL,
    wallet_id        UUID REFERENCES wallets(id), -- NULL for system treasury/settlement accounts
    user_id          UUID REFERENCES users(id),
    entry_type       VARCHAR(10) NOT NULL CHECK (entry_type IN ('DEBIT', 'CREDIT')),
    account_category VARCHAR(32) NOT NULL
                     CHECK (account_category IN ('USER_WALLET', 'FEE_REVENUE', 'SANDBOX_FLOAT', 'TELECOM_SETTLEMENT', 'AGENT_SETTLEMENT', 'MERCHANT_SETTLEMENT')),
    amount_cents     BIGINT NOT NULL CHECK (amount_cents >= 0),
    currency         CHAR(3) NOT NULL DEFAULT 'SDG',
    description      VARCHAR(200) NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 5. AGENTS, MERCHANTS, PAYMENTS, DEPOSITS, WITHDRAWALS, TELECOM, KYC, TICKETS, AUDIT LOGS
CREATE TABLE agents (
    id                     UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id                UUID NOT NULL UNIQUE REFERENCES users(id),
    agent_code             VARCHAR(32) NOT NULL UNIQUE,
    business_name          VARCHAR(120) NOT NULL,
    city                   VARCHAR(64) NOT NULL,
    tier                   VARCHAR(20) NOT NULL DEFAULT 'STANDARD' CHECK (tier IN ('STANDARD', 'CERTIFIED', 'MASTER')),
    kyc_verified           BOOLEAN NOT NULL DEFAULT FALSE,
    commission_rate_bps    INT NOT NULL DEFAULT 50,
    float_balance_cents    BIGINT NOT NULL DEFAULT 0 CHECK (float_balance_cents >= 0),
    total_commission_cents BIGINT NOT NULL DEFAULT 0 CHECK (total_commission_cents >= 0),
    status                 VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'SUSPENDED')),
    rejection_reason       VARCHAR(240),
    created_at             TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at             TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE merchants (
    id                       UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id                  UUID NOT NULL UNIQUE REFERENCES users(id),
    merchant_code            VARCHAR(32) NOT NULL UNIQUE,
    business_name            VARCHAR(120) NOT NULL,
    category                 VARCHAR(64) NOT NULL,
    qr_payload               VARCHAR(256) NOT NULL,
    total_sales_cents        BIGINT NOT NULL DEFAULT 0,
    settlement_pending_cents BIGINT NOT NULL DEFAULT 0,
    status                   VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'APPROVED', 'SUSPENDED')),
    created_at               TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at               TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE payments (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    merchant_id        UUID NOT NULL REFERENCES merchants(id),
    payer_uid          UUID REFERENCES users(id),
    amount_cents       BIGINT NOT NULL CHECK (amount_cents > 0),
    fee_cents          BIGINT NOT NULL DEFAULT 0,
    reference_code     VARCHAR(64) NOT NULL UNIQUE,
    status             VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'PAID', 'CANCELLED', 'REFUNDED')),
    verified_on_server BOOLEAN NOT NULL DEFAULT FALSE,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE deposits (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id          UUID NOT NULL REFERENCES users(id),
    wallet_id        UUID NOT NULL REFERENCES wallets(id),
    agent_id         UUID REFERENCES agents(id),
    source_provider  VARCHAR(64) NOT NULL,
    amount_cents     BIGINT NOT NULL CHECK (amount_cents > 0),
    fee_cents        BIGINT NOT NULL DEFAULT 0,
    reference_number VARCHAR(64) NOT NULL UNIQUE,
    status           VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE withdrawals (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id              UUID NOT NULL REFERENCES users(id),
    wallet_id            UUID NOT NULL REFERENCES wallets(id),
    agent_id             UUID REFERENCES agents(id),
    destination_provider VARCHAR(64) NOT NULL,
    amount_cents         BIGINT NOT NULL CHECK (amount_cents > 0),
    fee_cents            BIGINT NOT NULL DEFAULT 0,
    reference_number     VARCHAR(64) NOT NULL UNIQUE,
    status               VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    created_at           TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE telecom_services (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id          UUID NOT NULL REFERENCES users(id),
    provider         VARCHAR(20) NOT NULL CHECK (provider IN ('ZAIN', 'SUDANI', 'MTN')),
    service_type     VARCHAR(20) NOT NULL CHECK (service_type IN ('AIRTIME', 'DATA_BUNDLE')),
    phone_number     VARCHAR(20) NOT NULL,
    bundle_name      VARCHAR(100) NOT NULL,
    amount_cents     BIGINT NOT NULL CHECK (amount_cents > 0),
    fee_cents        BIGINT NOT NULL DEFAULT 0,
    reference_number VARCHAR(64) NOT NULL UNIQUE,
    adapter_mode     VARCHAR(20) NOT NULL DEFAULT 'SANDBOX',
    status           VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE notifications (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id      UUID NOT NULL REFERENCES users(id),
    title        VARCHAR(120) NOT NULL,
    body         VARCHAR(300) NOT NULL,
    category     VARCHAR(24) NOT NULL,
    reference_id VARCHAR(128),
    is_read      BOOLEAN NOT NULL DEFAULT FALSE,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE support_tickets (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id        UUID NOT NULL REFERENCES users(id),
    ticket_number  VARCHAR(40) NOT NULL UNIQUE,
    category       VARCHAR(24) NOT NULL,
    subject        VARCHAR(120) NOT NULL,
    message        TEXT NOT NULL,
    related_tx_ref VARCHAR(64),
    status         VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    admin_reply    TEXT,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE kyc_records (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id            UUID NOT NULL REFERENCES users(id),
    national_id_number VARCHAR(40) NOT NULL,
    full_name          VARCHAR(120) NOT NULL,
    phone              VARCHAR(20) NOT NULL,
    city               VARCHAR(64) NOT NULL,
    status             VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    reviewer_notes     TEXT,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE audit_logs (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id       UUID REFERENCES users(id),
    actor_uid     UUID NOT NULL,
    action        VARCHAR(80) NOT NULL,
    resource_type VARCHAR(64) NOT NULL,
    resource_id   VARCHAR(128) NOT NULL,
    details       TEXT NOT NULL,
    device_model  VARCHAR(100),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE payment_providers (
    code          VARCHAR(40) PRIMARY KEY,
    name_ar       VARCHAR(100) NOT NULL,
    name_en       VARCHAR(100) NOT NULL,
    provider_type VARCHAR(24) NOT NULL,
    enabled       BOOLEAN NOT NULL DEFAULT TRUE,
    sandbox_only  BOOLEAN NOT NULL DEFAULT TRUE,
    fee_bps       INT NOT NULL DEFAULT 50,
    min_fee_cents BIGINT NOT NULL DEFAULT 500,
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE commissions (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    agent_id     UUID NOT NULL REFERENCES agents(id),
    user_id      UUID NOT NULL REFERENCES users(id),
    tx_id        UUID NOT NULL REFERENCES transactions(id),
    tx_type      VARCHAR(40) NOT NULL,
    amount_cents BIGINT NOT NULL CHECK (amount_cents >= 0),
    status       VARCHAR(20) NOT NULL DEFAULT 'EARNED',
    created_at   TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE system_settings (
    id                 VARCHAR(32) PRIMARY KEY DEFAULT 'global',
    p2p_fee_bps        INT NOT NULL DEFAULT 100,
    min_p2p_fee_cents  BIGINT NOT NULL DEFAULT 500,
    max_single_tx_cents BIGINT NOT NULL DEFAULT 50000000,
    sandbox_enabled    BOOLEAN NOT NULL DEFAULT TRUE,
    maintenance_mode   BOOLEAN NOT NULL DEFAULT FALSE,
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_wallets_user ON wallets(user_id);
CREATE INDEX idx_tx_sender ON transactions(sender_uid, created_at DESC);
CREATE INDEX idx_tx_receiver ON transactions(receiver_uid, created_at DESC);
CREATE INDEX idx_ledger_tx ON ledger_entries(tx_id);
CREATE INDEX idx_ledger_wallet ON ledger_entries(wallet_id, created_at DESC);
CREATE INDEX idx_notif_user ON notifications(user_id, created_at DESC);
