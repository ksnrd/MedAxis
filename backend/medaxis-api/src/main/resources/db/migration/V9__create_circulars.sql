CREATE TABLE circulars (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    title VARCHAR(160) NOT NULL,
    message TEXT NOT NULL,
    expiry_date DATE,
    image_url VARCHAR(1000),
    image_path VARCHAR(255),
    image_content_type VARCHAR(100),
    created_by VARCHAR(100),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_circulars_created_at ON circulars (created_at DESC);
CREATE INDEX idx_circulars_active_expiry ON circulars (is_active, expiry_date);
