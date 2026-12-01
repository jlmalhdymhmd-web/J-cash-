-- J-CASH Relational Schema v2 (PostgreSQL) — Exact Tables for Cloud SQL / Backend Mirror
CREATE EXTENSION IF NOT EXISTS "pgcrypto";

CREATE TABLE IF NOT EXISTS users_wallets (
    id SERIAL PRIMARY KEY,
    wallet_id VARCHAR(20) UNIQUE NOT NULL,
    full_name VARCHAR(100) NOT NULL,
    phone_number VARCHAR(15) UNIQUE NOT NULL,
    pin_hash TEXT NOT NULL,
    balance DECIMAL(15, 2) DEFAULT 0.00 CHECK (balance >= 0),
    is_active BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS service_configs (
    service_code VARCHAR(50) PRIMARY KEY,
    service_name VARCHAR(100) NOT NULL,
    is_enabled BOOLEAN DEFAULT TRUE,
    fee_percentage DECIMAL(5, 2) DEFAULT 0.00,
    discount_percentage DECIMAL(5, 2) DEFAULT 0.00,
    min_version_required VARCHAR(10) DEFAULT '1.0.0'
);

CREATE TABLE IF NOT EXISTS transactions_ledger (
    tx_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    reference_no VARCHAR(100) UNIQUE NOT NULL,
    sender_wallet_id VARCHAR(20) REFERENCES users_wallets(wallet_id),
    receiver_wallet_id VARCHAR(20) REFERENCES users_wallets(wallet_id),
    service_code VARCHAR(50) REFERENCES service_configs(service_code),
    gross_amount DECIMAL(15, 2) NOT NULL,
    fee_amount DECIMAL(15, 2) DEFAULT 0.00,
    discount_amount DECIMAL(15, 2) DEFAULT 0.00,
    net_amount DECIMAL(15, 2) NOT NULL,
    status VARCHAR(20) DEFAULT 'COMPLETED',
    metadata JSONB,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS digital_products (
    product_id VARCHAR(50) PRIMARY KEY,
    provider_product_id VARCHAR(50) NOT NULL,
    service_code VARCHAR(50) REFERENCES service_configs(service_code),
    title VARCHAR(100) NOT NULL,
    category VARCHAR(20) NOT NULL,
    price_sdg DECIMAL(15, 2) NOT NULL,
    is_available BOOLEAN DEFAULT TRUE
);
