-- Convert order_date and created_at to timestamptz; existing values were written in UTC by the production server.
ALTER TABLE public.orders ALTER COLUMN order_date TYPE timestamp with time zone USING order_date AT TIME ZONE 'UTC';
ALTER TABLE public.users ALTER COLUMN created_at TYPE timestamp with time zone USING created_at AT TIME ZONE 'UTC';
