-- IRREVERSIBLE: keeps only the last 4 digits of card numbers; the remaining digits are destroyed and cannot be recovered.
ALTER TABLE public.credit_cards ALTER COLUMN card_no TYPE varchar(4) USING right(card_no, 4);
ALTER TABLE public.credit_cards RENAME COLUMN card_no TO card_last4;
ALTER TABLE public.credit_cards ADD CONSTRAINT credit_cards_card_last4_chk CHECK (card_last4 ~ '^[0-9]{4}$');
ALTER TABLE public.orders ALTER COLUMN card_no TYPE varchar(4) USING right(card_no, 4);
ALTER TABLE public.orders RENAME COLUMN card_no TO card_last4;
ALTER TABLE public.orders ADD CONSTRAINT orders_card_last4_chk CHECK (card_last4 ~ '^[0-9]{4}$');
