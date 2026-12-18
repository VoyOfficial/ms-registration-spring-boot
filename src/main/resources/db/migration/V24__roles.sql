CREATE TABLE IF NOT EXISTS registration.role
(
    id   bigserial   NOT NULL,
    name varchar(32) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_role_name UNIQUE (name)
);

INSERT INTO registration.role (name)
VALUES ('ADMIN'), ('CURATOR'), ('USER')
ON CONFLICT (name) DO NOTHING;

CREATE TABLE IF NOT EXISTS registration.user_role
(
    user_id bigint NOT NULL,
    role_id bigint NOT NULL,
    PRIMARY KEY (user_id, role_id),
    CONSTRAINT fk_user_role_user FOREIGN KEY (user_id) REFERENCES registration."user" (id),
    CONSTRAINT fk_user_role_role FOREIGN KEY (role_id) REFERENCES registration.role (id)
);
