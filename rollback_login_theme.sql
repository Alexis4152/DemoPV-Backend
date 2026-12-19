-- ============================================================
--  Boutique POS — ROLLBACK de migration_login_theme.sql
--  DB: safety_bmw_test  |  host: localhost
--  Run: psql -U postgres -d safety_bmw_test -f rollback_login_theme.sql
--
--  Quita el interruptor del tema de temporada del login.
--  ⚠ Úsalo JUNTO con regresar el backend a la versión anterior: con la versión nueva y
--  ddl-auto=update, Hibernate vuelve a crear la tabla al arrancar.
-- ============================================================

DROP TABLE IF EXISTS login_theme_config;
