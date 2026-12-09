-- Baseline. btree_gist enables the date-range exclusion constraint that
-- will make double booking impossible once the booking tables land.
CREATE EXTENSION IF NOT EXISTS btree_gist;
