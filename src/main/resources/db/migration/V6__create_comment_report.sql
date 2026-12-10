-- 댓글 신고 테이블
CREATE TABLE comment_report(

    report_id BIGINT NOT NULL AUTO_INCREMENT,

    comment_id BIGINT NOT NULL,
    reporter_member_id BIGINT NOT NULL,

    reason VARCHAR(255) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',

    reviewed_by_member_id BIGINT NULL,
    reviewed_at DATETIME(6) NULL,
    reviewed_note VARCHAR(255) NULL,

    version BIGINT NOT NULL DEFAULT 0,

    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,

    PRIMARY KEY (report_id),

    CONSTRAINT fk_comment_report_comment
        FOREIGN KEY (comment_id)
        REFERENCES comment (comment_id),

    CONSTRAINT fk_comment_report_reporter
        FOREIGN KEY (reporter_member_id)
        REFERENCES member (member_id),

    CONSTRAINT fk_comment_report_reviewer
        FOREIGN KEY (reviewed_by_member_id)
        REFERENCES member (member_id),

    CONSTRAINT uq_comment_report_once
        UNIQUE (comment_id, reporter_member_id),

    INDEX idx_comment_report_status_created (
            status,
            created_at,
            report_id
        ),

    INDEX idx_comment_report_reporter (
            reporter_member_id
        )
)