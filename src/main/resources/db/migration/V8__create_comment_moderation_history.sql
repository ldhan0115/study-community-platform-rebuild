-- 관리자 댓글 처리 이력 테이블
CREATE TABLE comment_moderation_history (

    history_id BIGINT NOT NULL AUTO_INCREMENT,

    comment_id BIGINT NOT NULL,
    actor_member_id BIGINT NOT NULL,
    report_id BIGINT NULL,

    action VARCHAR(30) NOT NULL,
    details VARCHAR(255) NOT NULL,

    changed_at DATETIME(6) NOT NULL,

    PRIMARY KEY (history_id),

    CONSTRAINT fk_comment_moderation_history_comment
        FOREIGN KEY (comment_id)
        REFERENCES comment (comment_id),

    CONSTRAINT fk_comment_moderation_history_actor
        FOREIGN KEY (actor_member_id)
        REFERENCES member (member_id),

    CONSTRAINT fk_comment_moderation_history_report
        FOREIGN KEY (report_id)
        REFERENCES comment_report (report_id),

    INDEX idx_comment_moderation_history_comment (
        comment_id,
        changed_at,
        history_id
    ),

    INDEX idx_comment_moderation_history_report (
        report_id
    )

) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
