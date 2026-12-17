CREATE TABLE push_keys (id INT PRIMARY KEY, public_key TEXT NOT NULL, private_key TEXT NOT NULL);
CREATE TABLE push_subscriptions (endpoint TEXT PRIMARY KEY, username TEXT NOT NULL);
