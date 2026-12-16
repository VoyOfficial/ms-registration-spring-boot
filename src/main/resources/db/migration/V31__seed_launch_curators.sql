-- Launch curators 101-104. The owner can staff only these four, including himself.
-- Personal columns are placeholders. There is no email or password on registration."user".
-- Curator role is a row in registration.curator. JWT claim userId is registration."user".id.

INSERT INTO registration."user" (
    id, name, surname, phone, date_birth, sex, marital_status, city, state, cpf, occupation)
VALUES
    (101, 'Marlon', 'Marques', '00000000000101', TIMESTAMP '1900-01-01', 'MALE', 'MARRIED', 'Placeholder', 'NA', '00000000101', 'Curador'),
    (102, 'Curadora 102', 'A informar', '00000000000102', TIMESTAMP '1900-01-01', 'FEMALE', 'MARRIED', 'Placeholder', 'NA', '00000000102', 'Curador'),
    (103, 'Jonatas', 'A informar', '00000000000103', TIMESTAMP '1900-01-01', 'DO_NOT_INFORM', 'SINGLE', 'Placeholder', 'NA', '00000000103', 'Curador'),
    (104, 'Lázaro', 'A informar', '00000000000104', TIMESTAMP '1900-01-01', 'DO_NOT_INFORM', 'SINGLE', 'Placeholder', 'NA', '00000000104', 'Curador')
ON CONFLICT (id) DO NOTHING;

INSERT INTO registration.curator (user_id, active)
VALUES (101, TRUE), (102, TRUE), (103, TRUE), (104, TRUE)
ON CONFLICT (user_id) DO NOTHING;

SELECT setval(
    pg_get_serial_sequence('registration."user"', 'id'),
    (SELECT GREATEST(COALESCE(MAX(id), 1), 104) FROM registration."user"));

SELECT setval(
    pg_get_serial_sequence('registration.curator', 'id'),
    (SELECT COALESCE(MAX(id), 1) FROM registration.curator));
