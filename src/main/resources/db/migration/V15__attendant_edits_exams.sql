-- O atendente passa a poder cadastrar e editar ofertas de exame da própria clínica (exame.editar).
-- O atalho de desativar (DELETE, exame.desativar) continua só com o gestor; ao editar, o atendente ainda pode
-- marcar a oferta como indisponível.
INSERT INTO position_permissions (position_id, permission_id)
SELECT p.id, m.id FROM positions p, permissions m
WHERE p.name = 'Atendente' AND m.resource = 'exame' AND m.action = 'editar'
ON CONFLICT DO NOTHING;
