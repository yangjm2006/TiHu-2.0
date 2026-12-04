-- A pickup belongs to the day it happened, even after a return, report or moderation.
CREATE TABLE bottle_pick (
    user_id BIGINT NOT NULL,
    bottle_id BIGINT NOT NULL,
    picked_at DATETIME NULL,
    PRIMARY KEY (user_id, bottle_id),
    KEY idx_bottle_pick_day (user_id, picked_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO bottle_pick (user_id, bottle_id, picked_at)
SELECT finder_id, id, found_at FROM bottle WHERE finder_id IS NOT NULL;

-- Older returns/reports only retained the interaction time. Preserve their old
-- daily accounting. GONE has no reliable acquisition date and counted as zero.
INSERT IGNORE INTO bottle_pick (user_id, bottle_id, picked_at)
SELECT t.user_id, t.bottle_id, CASE WHEN t.kind IN ('PASS', 'REPORT') THEN t.create_time END
FROM bottle_touch t JOIN bottle b ON b.id = t.bottle_id
WHERE t.user_id <> b.sender_id;

CREATE INDEX idx_bottle_expiry ON bottle (status, found_at);
