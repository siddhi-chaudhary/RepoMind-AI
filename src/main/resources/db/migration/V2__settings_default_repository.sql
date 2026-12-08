ALTER TABLE user_settings ADD CONSTRAINT fk_user_settings_default_repository
  FOREIGN KEY (default_repository_id) REFERENCES repositories (id) ON DELETE SET NULL;
