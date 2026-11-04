-- Đồng bộ bộ đếm ID tự tăng với dữ liệu hiện có.
-- Cần chạy lại mỗi khi chèn dữ liệu mẫu kèm sẵn ID (INSERT ... ("UserID", ...) VALUES (1, ...)),
-- nếu không thì lần INSERT tiếp theo từ ứng dụng sẽ lỗi "duplicate key ... _pkey".
-- An toàn khi chạy nhiều lần; chạy thủ công vì ddl-auto = none.
DO $$
DECLARE
    r record;
BEGIN
    FOR r IN
        SELECT c.table_name, c.column_name,
               pg_get_serial_sequence(format('%I', c.table_name), c.column_name) AS seq
        FROM information_schema.columns c
        WHERE c.table_schema = 'public'
          AND (c.column_default LIKE 'nextval%' OR c.is_identity = 'YES')
    LOOP
        EXECUTE format(
            'SELECT setval(%L, COALESCE((SELECT MAX(%I) FROM %I), 0) + 1, false)',
            r.seq, r.column_name, r.table_name);
    END LOOP;
END $$;
