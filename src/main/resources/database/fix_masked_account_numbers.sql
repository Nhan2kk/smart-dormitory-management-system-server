-- Seed data stored masked account numbers ("•••• •••• 1234"). Replace them with full digits (no masking).
UPDATE students
   SET account_number = '1903' || student_code
 WHERE account_number LIKE '••%' OR account_number LIKE '9704 3600 %';
