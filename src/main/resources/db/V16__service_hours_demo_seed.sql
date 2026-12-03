-- DỮ LIỆU DEMO CHO KHUNG GIỜ PHỤC VỤ (SE1-44)
-- Lưu ý: Đây là dữ liệu demo phục vụ kiểm thử ngoài giờ, KHÔNG phải giờ làm việc chính thức của phòng tâm lý.
-- Idempotent: chỉ chèn nếu bảng Service_Hours chưa có dòng cho DayOfWeek tương ứng.

INSERT INTO "Service_Hours" ("DayOfWeek", "OpenTime", "CloseTime")
SELECT d.day_of_week, d.open_time, d.close_time
FROM (
    VALUES
        (1, TIME '08:00:00', TIME '17:00:00'),
        (2, TIME '08:00:00', TIME '17:00:00'),
        (3, TIME '08:00:00', TIME '17:00:00'),
        (4, TIME '08:00:00', TIME '17:00:00'),
        (5, TIME '08:00:00', TIME '17:00:00'),
        (6, TIME '08:00:00', TIME '11:30:00')
) AS d(day_of_week, open_time, close_time)
WHERE NOT EXISTS (
    SELECT 1 FROM "Service_Hours" sh WHERE sh."DayOfWeek" = d.day_of_week
);
