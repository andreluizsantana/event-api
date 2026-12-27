-- psql -v user_id=... -f ops/admin-codes.sql
-- Somente após verificar o titular e o ID. A saída contém segredos de uso único.
\set ON_ERROR_STOP on
BEGIN;
UPDATE usuarios SET role = 'ADMIN', updated_at = now(), version = version + 1
WHERE id = :'user_id' AND ativo AND id > 0;
DELETE FROM sessoes WHERE usuario_id = :'user_id';
DELETE FROM recuperacoes WHERE usuario_id = :'user_id';
DELETE FROM codigos_admin WHERE usuario_id = :'user_id';
WITH codes AS MATERIALIZED (
    SELECT id, gen_random_uuid()::text AS code
    FROM usuarios CROSS JOIN generate_series(1, 10)
    WHERE id = :'user_id' AND ativo AND role = 'ADMIN'
), saved AS (
    INSERT INTO codigos_admin
    SELECT id, sha256(convert_to(code, 'UTF8')), now() + interval '30 days' FROM codes
    RETURNING codigo_hash
)
SELECT code FROM codes JOIN saved ON codigo_hash = sha256(convert_to(code, 'UTF8'));
COMMIT;
