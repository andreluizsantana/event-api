ALTER TABLE eventos ADD COLUMN usuario_id bigint REFERENCES usuarios(id);
ALTER TABLE eventos_aud ADD COLUMN usuario_id bigint;
UPDATE eventos SET usuario_id = 0 WHERE usuario_id IS NULL;
UPDATE eventos_aud SET usuario_id = 0 WHERE usuario_id IS NULL;
CREATE INDEX eventos_usuario_idx ON eventos(usuario_id, id);
CREATE INDEX eventos_aud_usuario_idx ON eventos_aud(id, usuario_id, rev);
