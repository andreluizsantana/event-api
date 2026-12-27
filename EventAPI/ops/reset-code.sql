-- psql -v user_id=... -f ops/reset-code.sql
-- Entregar o código somente ao titular verificado por canal independente.
\set ON_ERROR_STOP on
WITH code AS MATERIALIZED (
    SELECT id, gen_random_uuid()::text AS token FROM usuarios
    WHERE id = :'user_id' AND ativo AND role = 'USER'
), saved AS (
    INSERT INTO recuperacoes
    SELECT id, sha256(convert_to(token, 'UTF8')), now() + interval '15 minutes' FROM code
    ON CONFLICT (usuario_id) DO UPDATE SET
        token_hash = excluded.token_hash, expires_at = excluded.expires_at
    RETURNING usuario_id
)
SELECT token FROM code JOIN saved ON usuario_id = id;
