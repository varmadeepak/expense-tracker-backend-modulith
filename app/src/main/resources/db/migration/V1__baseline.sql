-- Baseline migration. Each module owns its tables, prefixed with its name:
--   transaction_*, insights_*, ingestion_*, users_*
-- Never edit a migration once it has been applied; add a new V<n>__ file instead.
SELECT 1;
