-- Suất trống GIẢ LẬP để demo đặt lịch (không tự chạy khi khởi động; chạy thủ công khi cần).
-- Mỗi chuyên viên đang hoạt động: các ngày thứ Hai - thứ Sáu trong 14 ngày tới,
-- 4 suất buổi sáng từ 08:00 và 4 suất buổi chiều từ 13:30, mỗi suất dài SessionDurationMinutes.
-- Chạy lại nhiều lần không tạo trùng: suất chồng giờ bị ex_avail_no_overlap chặn và bỏ qua.
SET TIME ZONE 'Asia/Ho_Chi_Minh';

WITH cfg AS (
    SELECT COALESCE((SELECT "SessionDurationMinutes" FROM "System_Config" WHERE "ConfigID" = 1), 50) AS minutes
), slots AS (
    SELECT c."CounselorID",
           d::date + s.session_start + (n * cfg.minutes) * INTERVAL '1 minute' AS start_time,
           cfg.minutes,
           'Phòng tham vấn ' || c."CounselorID" AS location
    FROM "Counselors" c
    JOIN "Users" u ON u."UserID" = c."CounselorID" AND u."Status" = 'ACTIVE' AND u."DeletedAt" IS NULL
    CROSS JOIN cfg
    CROSS JOIN generate_series(CURRENT_DATE, CURRENT_DATE + 13, INTERVAL '1 day') AS d
    CROSS JOIN (VALUES (TIME '08:00'), (TIME '13:30')) AS s(session_start)
    CROSS JOIN generate_series(0, 3) AS n
    WHERE EXTRACT(ISODOW FROM d) BETWEEN 1 AND 5
)
INSERT INTO "Counselor_Availability" ("CounselorID", "StartTime", "EndTime", "Location", "CreatedAt")
SELECT "CounselorID", start_time, start_time + minutes * INTERVAL '1 minute', location, LOCALTIMESTAMP
FROM slots
WHERE start_time > LOCALTIMESTAMP
ON CONFLICT DO NOTHING;
