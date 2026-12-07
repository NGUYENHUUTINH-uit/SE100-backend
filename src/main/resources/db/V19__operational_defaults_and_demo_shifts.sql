-- Khởi tạo thông số vận hành mặc định (Tên đơn vị, Đường dây nóng trường, SĐT nội bộ) và lịch trực mẫu tuần hiện tại.
-- Idempotent: chỉ điền giá trị còn trống và chỉ thêm ca trực cho ngày chưa có ca.

UPDATE "System_Config"
SET "UnitName" = COALESCE(NULLIF(BTRIM("UnitName"), ''), 'Phòng Tư vấn Tâm lý Sinh viên'),
    "EmergencyPhone" = COALESCE(NULLIF(BTRIM("EmergencyPhone"), ''), '0900000115')
WHERE "ConfigID" = 1;

UPDATE "Counselors" c
SET "InternalPhone" = '1' || LPAD(c."CounselorID"::text, 2, '0')
WHERE NULLIF(BTRIM(c."InternalPhone"), '') IS NULL;

DO $$
DECLARE
    v_admin_id INTEGER;
    v_counselors INTEGER[];
    v_len INTEGER;
    v_today DATE;
    v_date DATE;
    v_dow INTEGER;
    v_p1 INTEGER;
    v_b1 INTEGER;
    v_p2 INTEGER;
    v_b2 INTEGER;
    v_m_start TIMESTAMP;
    v_m_end TIMESTAMP;
    v_a_start TIMESTAMP;
    v_a_end TIMESTAMP;
BEGIN
    SELECT "UserID" INTO v_admin_id
    FROM "Users"
    WHERE "Role" = 'ADMIN' AND "Status" = 'ACTIVE' AND "DeletedAt" IS NULL
    ORDER BY "UserID"
    LIMIT 1;

    SELECT array_agg(c."CounselorID" ORDER BY c."CounselorID") INTO v_counselors
    FROM "Counselors" c
    JOIN "Users" u ON u."UserID" = c."CounselorID"
    WHERE u."Status" = 'ACTIVE' AND u."DeletedAt" IS NULL;

    v_len := COALESCE(array_length(v_counselors, 1), 0);
    IF v_len < 2 THEN
        RETURN;
    END IF;

    v_today := (NOW() AT TIME ZONE 'Asia/Ho_Chi_Minh')::date;

    FOR d_off IN 0..6 LOOP
        v_date := v_today + d_off;
        v_dow := EXTRACT(ISODOW FROM v_date)::int;
        -- Chủ Nhật không có giờ phục vụ mặc định
        IF v_dow = 7 THEN
            CONTINUE;
        END IF;

        IF EXISTS (SELECT 1 FROM "Duty_Shifts" ds WHERE ds."ShiftDate" = v_date) THEN
            CONTINUE;
        END IF;

        v_p1 := v_counselors[1 + (d_off % v_len)];
        v_b1 := v_counselors[1 + ((d_off + 1) % v_len)];

        v_m_start := v_date::timestamp + INTERVAL '8 hours';
        v_m_end := CASE WHEN v_dow = 6
                        THEN v_date::timestamp + INTERVAL '11 hours 30 minutes'
                        ELSE v_date::timestamp + INTERVAL '12 hours'
                   END;

        IF NOT EXISTS (
            SELECT 1 FROM "Duty_Shifts" ds
            WHERE tsrange(ds."StartTime", ds."EndTime") && tsrange(v_m_start, v_m_end)
        ) THEN
            INSERT INTO "Duty_Shifts" (
                "ShiftDate", "StartTime", "EndTime",
                "PrimaryCounselorID", "BackupCounselorID", "EscalationContactID", "CreatedAt"
            )
            VALUES (v_date, v_m_start, v_m_end, v_p1, v_b1, v_admin_id, NOW());
        END IF;

        IF v_dow <= 5 THEN
            IF v_len >= 4 THEN
                v_p2 := v_counselors[1 + ((d_off + 2) % v_len)];
                v_b2 := v_counselors[1 + ((d_off + 3) % v_len)];
            ELSE
                v_p2 := v_b1;
                v_b2 := v_p1;
            END IF;

            v_a_start := v_date::timestamp + INTERVAL '12 hours';
            v_a_end := v_date::timestamp + INTERVAL '17 hours';

            IF NOT EXISTS (
                SELECT 1 FROM "Duty_Shifts" ds
                WHERE tsrange(ds."StartTime", ds."EndTime") && tsrange(v_a_start, v_a_end)
            ) THEN
                INSERT INTO "Duty_Shifts" (
                    "ShiftDate", "StartTime", "EndTime",
                    "PrimaryCounselorID", "BackupCounselorID", "EscalationContactID", "CreatedAt"
                )
                VALUES (v_date, v_a_start, v_a_end, v_p2, v_b2, v_admin_id, NOW());
            END IF;
        END IF;
    END LOOP;
END $$;
