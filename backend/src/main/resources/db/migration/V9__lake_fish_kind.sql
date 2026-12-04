-- 书湖鱼种：每本书第一次以「读过」游进读者的书湖时随机选一种鱼的造型，之后一直不变。
-- 单独成表、不随书架记录删除，读者把书移出书架再标为读过，也还是原来那条鱼。
-- kind 的取值与前端 web/src/models/fish.ts 的 fishKinds 一致。
CREATE TABLE lake_fish (
    user_id BIGINT NOT NULL,
    book_id BIGINT NOT NULL,
    kind VARCHAR(16) NOT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, book_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 升级前已经在湖里的鱼：现在随机定下鱼种。
INSERT INTO lake_fish (user_id, book_id, kind)
SELECT c.user_id, c.book_id,
       ELT(1 + FLOOR(RAND() * 6), 'minnow', 'round', 'dart', 'angel', 'goldfish', 'striped')
FROM `collection` c
WHERE c.status = 'READ';
