-- MANTU JEWELLERS — Initial PostgreSQL Schema & Row Level Security
-- Package: com.mantujewellers.billing
-- Monetary values are stored strictly as BIGINT (paise: 1 INR = 100 paise).
-- Weights are stored strictly as NUMERIC(12,3) (grams to 3 decimal places).

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- 1. Shop Settings (Immutable identity fields enforced by trigger)
CREATE TABLE IF NOT EXISTS public.shop_settings (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_name TEXT NOT NULL DEFAULT 'MANTU JEWELLERS',
    shop_address TEXT NOT NULL DEFAULT 'BARAHAT, ISHIPUR, BHAGALPUR - 813206 (BHAGALPUR), BIHAR',
    gstin TEXT NOT NULL DEFAULT '10DFVPK0305H1ZS',
    shop_mobile TEXT,
    show_mobile_on_invoice BOOLEAN NOT NULL DEFAULT FALSE,
    default_paper_size TEXT NOT NULL DEFAULT 'A4' CHECK (default_paper_size IN ('A4', 'A5', 'THERMAL_80MM')),
    exchange_gst_mode TEXT NOT NULL DEFAULT 'AFTER_EXCHANGE_PROVISIONAL',
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Enforce immutable shop identity
CREATE OR REPLACE FUNCTION public.prevent_shop_identity_change()
RETURNS TRIGGER AS $$
BEGIN
    IF NEW.shop_name <> OLD.shop_name
       OR NEW.shop_address <> OLD.shop_address
       OR NEW.gstin <> OLD.gstin THEN
        RAISE EXCEPTION 'Shop name, address, and GSTIN are immutable';
    END IF;
    NEW.updated_at = now();
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_immutable_shop_identity ON public.shop_settings;
CREATE TRIGGER trg_immutable_shop_identity
    BEFORE UPDATE ON public.shop_settings
    FOR EACH ROW EXECUTE FUNCTION public.prevent_shop_identity_change();

-- 2. Profiles
CREATE TABLE IF NOT EXISTS public.profiles (
    id UUID PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
    full_name TEXT NOT NULL,
    role TEXT NOT NULL CHECK (role IN ('OWNER', 'STAFF')),
    email TEXT UNIQUE,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- 3. Licenses
CREATE TABLE IF NOT EXISTS public.licenses (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    activation_key_hash TEXT NOT NULL UNIQUE,
    max_devices INTEGER NOT NULL DEFAULT 3 CHECK (max_devices = 3),
    status TEXT NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'SUSPENDED', 'EXPIRED')),
    expires_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- 4. Devices (Max 3: MJ-M, MJ-O, MJ-L)
CREATE TABLE IF NOT EXISTS public.devices (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    device_code TEXT NOT NULL CHECK (device_code IN ('MJ-M', 'MJ-O', 'MJ-L')),
    hardware_id TEXT NOT NULL UNIQUE,
    device_name TEXT NOT NULL,
    license_id UUID NOT NULL REFERENCES public.licenses(id),
    activated_by UUID REFERENCES auth.users(id),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    activated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_verified_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    revoked_at TIMESTAMPTZ,
    revoked_by UUID REFERENCES auth.users(id),
    UNIQUE (license_id, device_code)
);

-- 5. FCM Tokens
CREATE TABLE IF NOT EXISTS public.fcm_tokens (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    device_code TEXT NOT NULL CHECK (device_code IN ('MJ-M', 'MJ-O', 'MJ-L')),
    token TEXT NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (user_id, device_code)
);

-- 6. Customers
CREATE TABLE IF NOT EXISTS public.customers (
    id UUID PRIMARY KEY,
    name TEXT NOT NULL,
    mobile TEXT,
    address TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_customers_name ON public.customers(name);
CREATE INDEX IF NOT EXISTS idx_customers_mobile ON public.customers(mobile);

-- 7. Daily Rates (paise per gram)
CREATE TABLE IF NOT EXISTS public.daily_rates (
    id UUID PRIMARY KEY,
    rate_date DATE NOT NULL,
    gold_24k_paise BIGINT NOT NULL CHECK (gold_24k_paise > 0),
    gold_22k_paise BIGINT NOT NULL CHECK (gold_22k_paise > 0),
    gold_18k_paise BIGINT NOT NULL CHECK (gold_18k_paise > 0),
    gold_14k_paise BIGINT NOT NULL CHECK (gold_14k_paise > 0),
    silver_999_paise BIGINT NOT NULL CHECK (silver_999_paise > 0),
    silver_925_paise BIGINT NOT NULL CHECK (silver_925_paise > 0),
    silver_80_paise BIGINT NOT NULL CHECK (silver_80_paise > 0),
    updated_by UUID REFERENCES auth.users(id),
    device_code TEXT NOT NULL CHECK (device_code IN ('MJ-M', 'MJ-O', 'MJ-L')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_daily_rates_date ON public.daily_rates(rate_date DESC, created_at DESC);

-- 8. Bills
CREATE TABLE IF NOT EXISTS public.bills (
    id UUID PRIMARY KEY,
    bill_number TEXT NOT NULL,
    device_series TEXT NOT NULL CHECK (device_series IN ('MJ-M', 'MJ-O', 'MJ-L')),
    financial_year TEXT NOT NULL,
    sequence_number INTEGER NOT NULL CHECK (sequence_number > 0),
    bill_date DATE NOT NULL,
    customer_id UUID REFERENCES public.customers(id),
    customer_name TEXT NOT NULL,
    customer_mobile TEXT,
    customer_address TEXT,
    gst_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    subtotal_paise BIGINT NOT NULL DEFAULT 0,
    discount_type TEXT NOT NULL DEFAULT 'NONE' CHECK (discount_type IN ('NONE', 'FIXED', 'PERCENTAGE')),
    discount_input_paise BIGINT NOT NULL DEFAULT 0,
    discount_amount_paise BIGINT NOT NULL DEFAULT 0,
    metal_taxable_paise BIGINT NOT NULL DEFAULT 0,
    making_taxable_paise BIGINT NOT NULL DEFAULT 0,
    stone_taxable_paise BIGINT NOT NULL DEFAULT 0,
    metal_cgst_paise BIGINT NOT NULL DEFAULT 0,
    metal_sgst_paise BIGINT NOT NULL DEFAULT 0,
    making_cgst_paise BIGINT NOT NULL DEFAULT 0,
    making_sgst_paise BIGINT NOT NULL DEFAULT 0,
    stone_gst_rate_bps INTEGER NOT NULL DEFAULT 300,
    stone_cgst_paise BIGINT NOT NULL DEFAULT 0,
    stone_sgst_paise BIGINT NOT NULL DEFAULT 0,
    total_gst_paise BIGINT NOT NULL DEFAULT 0,
    exchange_value_paise BIGINT NOT NULL DEFAULT 0,
    round_off_paise BIGINT NOT NULL DEFAULT 0,
    grand_total_paise BIGINT NOT NULL DEFAULT 0,
    paid_amount_paise BIGINT NOT NULL DEFAULT 0,
    outstanding_amount_paise BIGINT NOT NULL DEFAULT 0,
    status TEXT NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'CANCELLED')),
    cancel_reason TEXT,
    device_code TEXT NOT NULL CHECK (device_code IN ('MJ-M', 'MJ-O', 'MJ-L')),
    created_by UUID REFERENCES auth.users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (bill_number, financial_year)
);
CREATE INDEX IF NOT EXISTS idx_bills_date ON public.bills(bill_date DESC);
CREATE INDEX IF NOT EXISTS idx_bills_customer ON public.bills(customer_name);
CREATE INDEX IF NOT EXISTS idx_bills_status ON public.bills(status);

-- 9. Bill Items
CREATE TABLE IF NOT EXISTS public.bill_items (
    id UUID PRIMARY KEY,
    bill_id UUID NOT NULL REFERENCES public.bills(id) ON DELETE CASCADE,
    item_order INTEGER NOT NULL DEFAULT 0,
    item_name TEXT NOT NULL,
    metal TEXT NOT NULL CHECK (metal IN ('GOLD', 'SILVER')),
    purity TEXT NOT NULL,
    gross_weight_grams NUMERIC(12,3) NOT NULL CHECK (gross_weight_grams > 0),
    less_weight_grams NUMERIC(12,3) NOT NULL DEFAULT 0 CHECK (less_weight_grams >= 0),
    net_weight_grams NUMERIC(12,3) NOT NULL CHECK (net_weight_grams > 0),
    rate_per_gram_paise BIGINT NOT NULL CHECK (rate_per_gram_paise > 0),
    metal_value_paise BIGINT NOT NULL,
    making_type TEXT NOT NULL CHECK (making_type IN ('PERCENTAGE', 'PER_GRAM', 'FLAT')),
    making_input_scaled BIGINT NOT NULL DEFAULT 0,
    making_amount_paise BIGINT NOT NULL DEFAULT 0,
    stone_charge_paise BIGINT NOT NULL DEFAULT 0,
    huid TEXT,
    item_amount_paise BIGINT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_bill_items_bill_id ON public.bill_items(bill_id);

-- 10. Exchanges
CREATE TABLE IF NOT EXISTS public.exchanges (
    id UUID PRIMARY KEY,
    bill_id UUID NOT NULL REFERENCES public.bills(id) ON DELETE CASCADE,
    metal TEXT NOT NULL CHECK (metal IN ('GOLD', 'SILVER')),
    purity TEXT NOT NULL,
    weight_grams NUMERIC(12,3) NOT NULL CHECK (weight_grams > 0),
    rate_per_gram_paise BIGINT NOT NULL CHECK (rate_per_gram_paise > 0),
    deduction_bps INTEGER NOT NULL DEFAULT 0 CHECK (deduction_bps >= 0 AND deduction_bps <= 10000),
    exchange_value_paise BIGINT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_exchanges_bill_id ON public.exchanges(bill_id);

-- 11. Payments
CREATE TABLE IF NOT EXISTS public.payments (
    id UUID PRIMARY KEY,
    bill_id UUID NOT NULL REFERENCES public.bills(id) ON DELETE CASCADE,
    payment_date DATE NOT NULL,
    amount_paise BIGINT NOT NULL CHECK (amount_paise > 0),
    payment_mode TEXT NOT NULL CHECK (payment_mode IN ('CASH', 'UPI', 'CARD', 'BANK')),
    note TEXT,
    received_by UUID REFERENCES auth.users(id),
    device_code TEXT NOT NULL CHECK (device_code IN ('MJ-M', 'MJ-O', 'MJ-L')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_payments_bill_id ON public.payments(bill_id);
CREATE INDEX IF NOT EXISTS idx_payments_date ON public.payments(payment_date DESC);

-- 12. Audit Logs (Append-only)
CREATE TABLE IF NOT EXISTS public.audit_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    entity_type TEXT NOT NULL,
    entity_id TEXT NOT NULL,
    action TEXT NOT NULL,
    field_name TEXT,
    old_value TEXT,
    new_value TEXT,
    reason TEXT,
    user_id UUID REFERENCES auth.users(id),
    device_code TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_audit_logs_entity ON public.audit_logs(entity_type, entity_id);

-- 13. Archives
CREATE TABLE IF NOT EXISTS public.archives (
    id UUID PRIMARY KEY,
    archive_month TEXT NOT NULL,
    bill_count INTEGER NOT NULL,
    total_grand_paise BIGINT NOT NULL,
    checksum_sha256 TEXT NOT NULL,
    device_code TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ============================================================
-- ROW LEVEL SECURITY (RLS)
-- ============================================================
ALTER TABLE public.shop_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.licenses ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.devices ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.fcm_tokens ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.customers ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.daily_rates ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.bills ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.bill_items ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.exchanges ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.payments ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.audit_logs ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.archives ENABLE ROW LEVEL SECURITY;

-- Helper: verify caller is an active authenticated profile
CREATE OR REPLACE FUNCTION public.is_active_staff()
RETURNS BOOLEAN AS $$
    SELECT EXISTS (
        SELECT 1 FROM public.profiles
        WHERE id = auth.uid() AND is_active = TRUE
    );
$$ LANGUAGE sql SECURITY DEFINER STABLE;

CREATE OR REPLACE FUNCTION public.is_owner()
RETURNS BOOLEAN AS $$
    SELECT EXISTS (
        SELECT 1 FROM public.profiles
        WHERE id = auth.uid() AND is_active = TRUE AND role = 'OWNER'
    );
$$ LANGUAGE sql SECURITY DEFINER STABLE;

-- Policies
CREATE POLICY "Authenticated staff read shop_settings" ON public.shop_settings
    FOR SELECT USING (public.is_active_staff());
CREATE POLICY "Owner update shop_settings" ON public.shop_settings
    FOR UPDATE USING (public.is_owner());

CREATE POLICY "Staff read own profile or owner reads all" ON public.profiles
    FOR SELECT USING (auth.uid() = id OR public.is_owner());

CREATE POLICY "Staff read devices" ON public.devices
    FOR SELECT USING (public.is_active_staff());

CREATE POLICY "Staff manage own fcm_tokens" ON public.fcm_tokens
    FOR ALL USING (auth.uid() = user_id);

CREATE POLICY "Staff CRUD customers" ON public.customers
    FOR ALL USING (public.is_active_staff()) WITH CHECK (public.is_active_staff());

CREATE POLICY "Staff read/insert daily_rates" ON public.daily_rates
    FOR SELECT USING (public.is_active_staff());
CREATE POLICY "Staff insert daily_rates" ON public.daily_rates
    FOR INSERT WITH CHECK (public.is_active_staff());

CREATE POLICY "Staff CRUD bills" ON public.bills
    FOR SELECT USING (public.is_active_staff());
CREATE POLICY "Staff insert bills" ON public.bills
    FOR INSERT WITH CHECK (public.is_active_staff());
CREATE POLICY "Staff update bills" ON public.bills
    FOR UPDATE USING (public.is_active_staff());

CREATE POLICY "Staff CRUD bill_items" ON public.bill_items
    FOR ALL USING (public.is_active_staff()) WITH CHECK (public.is_active_staff());

CREATE POLICY "Staff CRUD exchanges" ON public.exchanges
    FOR ALL USING (public.is_active_staff()) WITH CHECK (public.is_active_staff());

CREATE POLICY "Staff read/insert payments" ON public.payments
    FOR SELECT USING (public.is_active_staff());
CREATE POLICY "Staff insert payments" ON public.payments
    FOR INSERT WITH CHECK (public.is_active_staff());

CREATE POLICY "Staff read/insert audit_logs" ON public.audit_logs
    FOR SELECT USING (public.is_active_staff());
CREATE POLICY "Staff insert audit_logs" ON public.audit_logs
    FOR INSERT WITH CHECK (public.is_active_staff());

CREATE POLICY "Staff read/insert archives" ON public.archives
    FOR ALL USING (public.is_active_staff()) WITH CHECK (public.is_active_staff());

-- Enable Realtime
ALTER PUBLICATION supabase_realtime ADD TABLE public.bills;
ALTER PUBLICATION supabase_realtime ADD TABLE public.payments;
ALTER PUBLICATION supabase_realtime ADD TABLE public.daily_rates;
ALTER PUBLICATION supabase_realtime ADD TABLE public.devices;

-- Seed default shop settings row
INSERT INTO public.shop_settings (shop_name, shop_address, gstin)
VALUES (
    'MANTU JEWELLERS',
    'BARAHAT, ISHIPUR, BHAGALPUR - 813206 (BHAGALPUR), BIHAR',
    '10DFVPK0305H1ZS'
)
ON CONFLICT DO NOTHING;
