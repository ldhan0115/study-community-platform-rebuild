CREATE TABLE application_status_history(

    history_id BIGINT NOT NULL AUTO_INCREMENT,
    application_id BIGINT NOT NULL,
    actor_member_id BIGINT NOT NULL,
    action VARCHAR(20) NOT NULL,
    from_status VARCHAR(20) NOT NULL,
    to_status VARCHAR(20) NOT NULL,
    changed_at DATETIME(6) NOT NULL,

    CONSTRAINT pk_application_history PRIMARY KEY (history_id),

    CONSTRAINT fk_application_history_application
        FOREIGN KEY (application_id)
        REFERENCES application (application_id),

    CONSTRAINT fk_application_history_actor
        FOREIGN KEY (actor_member_id)
        REFERENCES member (member_id),

    INDEX idx_application_history_application_time(
        application_id,
        changed_at,
        history_id
    ),

    INDEX idx_application_history_actor(actor_member_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;