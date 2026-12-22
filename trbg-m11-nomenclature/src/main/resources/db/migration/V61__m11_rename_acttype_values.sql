-- Нови наименования на ACTTYPE. Кодовете не се менят, затова и вече вписаните актове
-- се показват с новите имена. В „Сигнатура" първата буква вече е на кирилица (в V11 е латинска).
UPDATE nomenclature_value
   SET name = CASE code
       WHEN 'SIGNNA' THEN 'Сигнатура на акт на Народното събрание'
       WHEN 'NUMOK' THEN 'Номер на консултацията на акт от Портала за обществени консултации'
       WHEN 'OTHER' THEN 'Друг'
   END
 WHERE type = 'ACTTYPE'
   AND code IN ('SIGNNA', 'NUMOK', 'OTHER');
