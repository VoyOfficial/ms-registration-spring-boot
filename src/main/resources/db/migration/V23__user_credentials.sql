ALTER TABLE registration."user" ADD COLUMN IF NOT EXISTS email varchar(255);
ALTER TABLE registration."user" ADD COLUMN IF NOT EXISTS password_hash varchar(255);

ALTER TABLE registration."user" ALTER COLUMN name DROP NOT NULL;
ALTER TABLE registration."user" ALTER COLUMN surname DROP NOT NULL;
ALTER TABLE registration."user" ALTER COLUMN phone DROP NOT NULL;
ALTER TABLE registration."user" ALTER COLUMN date_birth DROP NOT NULL;
ALTER TABLE registration."user" ALTER COLUMN sex DROP NOT NULL;
ALTER TABLE registration."user" ALTER COLUMN marital_status DROP NOT NULL;
ALTER TABLE registration."user" ALTER COLUMN city DROP NOT NULL;
ALTER TABLE registration."user" ALTER COLUMN state DROP NOT NULL;
ALTER TABLE registration."user" ALTER COLUMN cpf DROP NOT NULL;
ALTER TABLE registration."user" ALTER COLUMN occupation DROP NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_user_email_lower
    ON registration."user" (lower(email));
