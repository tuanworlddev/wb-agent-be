CREATE TABLE wb_sync_state (
    sync_name VARCHAR(255) PRIMARY KEY,
    cursor_updated_at TIMESTAMP WITH TIME ZONE,
    cursor_nm_id BIGINT,
    last_successful_sync_at TIMESTAMP WITH TIME ZONE,
    status VARCHAR(50)
);

CREATE TABLE wb_sync_log (
    id BIGSERIAL PRIMARY KEY,
    sync_name VARCHAR(255) NOT NULL,
    started_at TIMESTAMP WITH TIME ZONE NOT NULL,
    finished_at TIMESTAMP WITH TIME ZONE,
    records_processed INT DEFAULT 0,
    status VARCHAR(50),
    error_message TEXT
);

CREATE TABLE wb_card (
    nm_id BIGINT PRIMARY KEY,
    imt_id BIGINT NOT NULL,
    nm_uuid VARCHAR(255),
    vendor_code VARCHAR(255),
    brand VARCHAR(255),
    title VARCHAR(500),
    subject_id INT,
    subject_name VARCHAR(255),
    description TEXT,
    dimension_length INT,
    dimension_width INT,
    dimension_height INT,
    weight_brutto DOUBLE PRECISION,
    dimension_is_valid BOOLEAN,
    photos JSONB,
    characteristics JSONB,
    created_at TIMESTAMP WITH TIME ZONE,
    updated_at TIMESTAMP WITH TIME ZONE,
    synced_at TIMESTAMP WITH TIME ZONE
);

CREATE TABLE wb_card_size (
    chrt_id BIGINT PRIMARY KEY,
    nm_id BIGINT NOT NULL,
    tech_size VARCHAR(255),
    wb_size VARCHAR(255),
    skus JSONB,
    CONSTRAINT fk_wb_card_size_nm_id FOREIGN KEY (nm_id) REFERENCES wb_card (nm_id) ON DELETE CASCADE
);

-- Indexes for querying
CREATE INDEX idx_wb_card_imt_id ON wb_card(imt_id);
CREATE INDEX idx_wb_card_nm_uuid ON wb_card(nm_uuid);
CREATE INDEX idx_wb_card_vendor_code ON wb_card(vendor_code);
CREATE INDEX idx_wb_card_brand ON wb_card(brand);
CREATE INDEX idx_wb_card_size_nm_id ON wb_card_size(nm_id);
CREATE INDEX idx_wb_sync_log_sync_name ON wb_sync_log(sync_name);
