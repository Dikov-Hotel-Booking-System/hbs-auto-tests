insert into users (id, username, password, role) overriding system value
values (10001, 'booking_owner', 'password', 'USER'),
       (10002, 'booking_other_user', 'password', 'USER'),
       (10003, 'booking_without_history', 'password', 'USER');

insert into bookings (id, user_id, room_id, request_id, start_date, end_date, status, created_at) overriding system value
values (100, 10001, 201, '00000000-0000-0000-0000-000000000100', '2026-12-03', '2026-12-04', 'CANCELLED', '2026-12-01 10:00:00'),
       (101, 10001, 202, '00000000-0000-0000-0000-000000000101', '2026-12-05', '2026-12-06', 'CONFIRMED', '2026-12-02 10:00:00'),
       (102, 10001, 203, '00000000-0000-0000-0000-000000000102', '2026-12-07', '2026-12-08', 'PENDING', '2026-12-01 10:00:00'),
       (103, 10002, 204, '00000000-0000-0000-0000-000000000103', '2026-12-09', '2026-12-10', 'CONFIRMED', '2026-12-02 11:00:00');
