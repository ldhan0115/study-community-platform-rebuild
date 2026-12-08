ALTER TABLE comment

ADD COLUMN hidden_at DATETIME(6) NULL,

ADD COLUMN hidden_by_member_id BIGINT NULL,

ADD COLUMN hidden_reason VARCHAR(255) NULL,

ADD CONSTRAINT fk_comment_hidden_by_member
    FOREIGN KEY (hidden_by_member_id)
    REFERENCES member (member_id),

ADD INDEX idx_comment_hidden_list (
    deleted_at,
    hidden_at,
    comment_id
    );
