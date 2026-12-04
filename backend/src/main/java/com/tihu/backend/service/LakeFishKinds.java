package com.tihu.backend.service;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 书湖鱼种：一本书第一次以「读过」游进读者的书湖时随机选一种鱼的造型，存进 lake_fish，以后不再改。
 * KINDS 与前端 web/src/models/fish.ts 的 fishKinds 保持一致；以后新增鱼种只往后加，已存的鱼不受影响。
 */
@Component
public class LakeFishKinds {

    public static final List<String> KINDS = List.of("minnow", "round", "dart", "angel", "goldfish", "striped");

    private final JdbcClient jdbc;

    public LakeFishKinds(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** 这条鱼还没有鱼种时随机定一个；已经有了就保持原样（INSERT IGNORE 并发下也只会定一次）。 */
    public void ensure(long userId, long bookId) {
        String kind = KINDS.get(ThreadLocalRandom.current().nextInt(KINDS.size()));
        jdbc.sql("INSERT IGNORE INTO lake_fish (user_id, book_id, kind) VALUES (:user, :book, :kind)")
                .param("user", userId)
                .param("book", bookId)
                .param("kind", kind)
                .update();
    }
}
