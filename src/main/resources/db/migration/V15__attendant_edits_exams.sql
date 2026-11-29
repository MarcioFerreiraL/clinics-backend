-- O atendente passa a poder cadastrar e editar ofertas de exame da própria clínica (exame.editar).
-- Desativar uma oferta (exame.desativar) continua só com o gestor.
INSERT INTO position_permissions (position_id, permission_id)
SELECT p.id, m.id FROM positions p, permissions m
WHERE p.name = 'Atendente' AND m.resource = 'exame' AND m.action = 'editar'
ON CONFLICT DO NOTHING;
