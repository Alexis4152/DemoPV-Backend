-- ============================================================
--  Boutique POS — ROLLBACK de migration_cash_day_reports.sql
--  DB: safety_bmw_test  |  host: localhost
--  Run: psql -U postgres -d safety_bmw_test -f rollback_cash_day_reports.sql
--
--  Quita los reportes de fin de día guardados y la liga de los cortes con ellos.
--  ⚠ BORRA el historial de envíos (estado, intentos, destinatarios). Los cortes NO se tocan.
--  ⚠ Úsalo JUNTO con regresar el backend a la versión anterior: con la versión nueva y
--  ddl-auto=update, Hibernate vuelve a crear la tabla y la columna al arrancar.
-- ============================================================

ALTER TABLE cash_cuts DROP COLUMN IF EXISTS day_report_id;
DROP TABLE IF EXISTS cash_day_reports;
