CREATE TABLE IF NOT EXISTS operators (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  full_name VARCHAR(100) NOT NULL,
  email VARCHAR(190) NOT NULL UNIQUE,
  password_hash VARCHAR(255) NOT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS collectors (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(100) NOT NULL,
  active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE IF NOT EXISTS waste_bins (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  bin_code VARCHAR(32) NOT NULL UNIQUE,
  location VARCHAR(160) NOT NULL,
  category VARCHAR(30) NOT NULL,
  capacity_litres INT NOT NULL,
  fill_percent DECIMAL(5,2) NOT NULL DEFAULT 0,
  last_emptied_at DATETIME NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  CONSTRAINT chk_bin_capacity CHECK (capacity_litres > 0),
  CONSTRAINT chk_bin_fill CHECK (fill_percent >= 0 AND fill_percent <= 100),
  KEY idx_bins_fill_percent (fill_percent)
);

CREATE TABLE IF NOT EXISTS collections (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  bin_id BIGINT NOT NULL,
  collector_id BIGINT NULL,
  recorded_by BIGINT NULL,
  collected_at DATETIME NOT NULL,
  weight_kg DECIMAL(10,2) NULL,
  CONSTRAINT fk_collection_bin FOREIGN KEY (bin_id) REFERENCES waste_bins(id),
  CONSTRAINT fk_collection_collector FOREIGN KEY (collector_id) REFERENCES collectors(id),
  CONSTRAINT fk_collection_operator FOREIGN KEY (recorded_by) REFERENCES operators(id),
  KEY idx_collections_collected_at (collected_at)
);
