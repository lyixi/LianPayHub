INSERT INTO website_redirect (source_key, source_url, target_url, status_code, enabled, created_at, updated_at)
VALUES (SHA2('lyixi.com/?S_id=100&type=productinfo', 256),
        'https://lyixi.com/?type=productinfo&S_id=100', '/product/writing-world', 301, 1, NOW(6), NOW(6));
