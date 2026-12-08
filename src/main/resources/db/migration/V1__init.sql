-- RepoMind AI schema (MySQL 8)

CREATE TABLE users (
  id BIGINT NOT NULL AUTO_INCREMENT,
  created_at DATETIME(6) NOT NULL,
  email VARCHAR(190) NOT NULL,
  full_name VARCHAR(120) NOT NULL,
  password_hash VARCHAR(100) NOT NULL,
  session_version INT NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk_users_email UNIQUE (email)
);

CREATE TABLE github_integrations (
  id BIGINT NOT NULL AUTO_INCREMENT,
  created_at DATETIME(6) NOT NULL,
  user_id BIGINT NOT NULL,
  github_login VARCHAR(100) NOT NULL,
  encrypted_token VARCHAR(1000) NOT NULL,
  scopes VARCHAR(200) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk_github_integrations_user_id UNIQUE (user_id),
  CONSTRAINT fk_github_integrations_user_id FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE TABLE user_settings (
  id BIGINT NOT NULL AUTO_INCREMENT,
  created_at DATETIME(6) NOT NULL,
  user_id BIGINT NOT NULL,
  default_repository_id BIGINT,
  default_branch VARCHAR(200),
  languages VARCHAR(200) NOT NULL,
  min_severity VARCHAR(20) NOT NULL,
  search_mode VARCHAR(20) NOT NULL,
  use_ai_review BOOLEAN NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk_user_settings_user_id UNIQUE (user_id),
  CONSTRAINT fk_user_settings_user_id FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE TABLE repositories (
  id BIGINT NOT NULL AUTO_INCREMENT,
  created_at DATETIME(6) NOT NULL,
  user_id BIGINT NOT NULL,
  owner VARCHAR(100) NOT NULL,
  name VARCHAR(100) NOT NULL,
  description VARCHAR(1000),
  html_url VARCHAR(300) NOT NULL,
  private_repo BOOLEAN NOT NULL,
  default_branch VARCHAR(200) NOT NULL,
  selected_branch VARCHAR(200) NOT NULL,
  languages_json VARCHAR(2000),
  remote_updated_at DATETIME(6),
  index_status VARCHAR(20) NOT NULL,
  last_indexed_commit VARCHAR(64),
  last_indexed_at DATETIME(6),
  index_error VARCHAR(1000),
  embedding_model VARCHAR(120),
  PRIMARY KEY (id),
  CONSTRAINT fk_repositories_user_id FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT uk_repositories_0 UNIQUE (user_id,owner,name)
);

CREATE TABLE repository_branches (
  id BIGINT NOT NULL AUTO_INCREMENT,
  created_at DATETIME(6) NOT NULL,
  repository_id BIGINT NOT NULL,
  name VARCHAR(200) NOT NULL,
  head_sha VARCHAR(64) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT fk_repository_branches_repository_id FOREIGN KEY (repository_id) REFERENCES repositories (id) ON DELETE CASCADE,
  CONSTRAINT uk_repository_branches_0 UNIQUE (repository_id,name)
);

CREATE TABLE repository_revisions (
  id BIGINT NOT NULL AUTO_INCREMENT,
  created_at DATETIME(6) NOT NULL,
  repository_id BIGINT NOT NULL,
  branch VARCHAR(200) NOT NULL,
  commit_sha VARCHAR(64) NOT NULL,
  file_count INT NOT NULL,
  chunk_count INT NOT NULL,
  skipped_count INT NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT fk_repository_revisions_repository_id FOREIGN KEY (repository_id) REFERENCES repositories (id) ON DELETE CASCADE,
  KEY idx_repository_revisions_0 (repository_id)
);

CREATE TABLE repository_files (
  id BIGINT NOT NULL AUTO_INCREMENT,
  created_at DATETIME(6) NOT NULL,
  repository_id BIGINT NOT NULL,
  path VARCHAR(700) NOT NULL,
  path_hash VARCHAR(64) NOT NULL,
  language VARCHAR(20) NOT NULL,
  blob_sha VARCHAR(64) NOT NULL,
  commit_sha VARCHAR(64) NOT NULL,
  size_bytes BIGINT NOT NULL,
  line_count INT NOT NULL,
  package_name VARCHAR(300),
  imports MEDIUMTEXT,
  symbols MEDIUMTEXT,
  content MEDIUMTEXT NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT fk_repository_files_repository_id FOREIGN KEY (repository_id) REFERENCES repositories (id) ON DELETE CASCADE,
  CONSTRAINT uk_repository_files_0 UNIQUE (repository_id,path_hash)
);

CREATE TABLE code_chunks (
  id BIGINT NOT NULL AUTO_INCREMENT,
  created_at DATETIME(6) NOT NULL,
  repository_id BIGINT NOT NULL,
  file_id BIGINT NOT NULL,
  file_path VARCHAR(700) NOT NULL,
  language VARCHAR(20) NOT NULL,
  content MEDIUMTEXT NOT NULL,
  start_line INT NOT NULL,
  end_line INT NOT NULL,
  symbol_name VARCHAR(300),
  commit_sha VARCHAR(64) NOT NULL,
  embedding MEDIUMBLOB,
  embedding_model VARCHAR(120),
  PRIMARY KEY (id),
  CONSTRAINT fk_code_chunks_repository_id FOREIGN KEY (repository_id) REFERENCES repositories (id) ON DELETE CASCADE,
  CONSTRAINT fk_code_chunks_file_id FOREIGN KEY (file_id) REFERENCES repository_files (id) ON DELETE CASCADE,
  KEY idx_code_chunks_0 (repository_id),
  KEY idx_code_chunks_1 (file_id)
);

CREATE TABLE indexing_jobs (
  id BIGINT NOT NULL AUTO_INCREMENT,
  created_at DATETIME(6) NOT NULL,
  user_id BIGINT NOT NULL,
  repository_id BIGINT NOT NULL,
  branch VARCHAR(200) NOT NULL,
  status VARCHAR(20) NOT NULL,
  progress INT NOT NULL,
  attempts INT NOT NULL,
  message VARCHAR(1000),
  cancel_requested BOOLEAN NOT NULL,
  active_key VARCHAR(40),
  finished_at DATETIME(6),
  PRIMARY KEY (id),
  CONSTRAINT fk_indexing_jobs_user_id FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_indexing_jobs_repository_id FOREIGN KEY (repository_id) REFERENCES repositories (id) ON DELETE CASCADE,
  CONSTRAINT uk_indexing_jobs_active_key UNIQUE (active_key),
  KEY idx_indexing_jobs_0 (repository_id)
);

CREATE TABLE conversations (
  id BIGINT NOT NULL AUTO_INCREMENT,
  created_at DATETIME(6) NOT NULL,
  user_id BIGINT NOT NULL,
  repository_id BIGINT NOT NULL,
  title VARCHAR(200) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT fk_conversations_user_id FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_conversations_repository_id FOREIGN KEY (repository_id) REFERENCES repositories (id) ON DELETE CASCADE,
  KEY idx_conversations_0 (user_id)
);

CREATE TABLE messages (
  id BIGINT NOT NULL AUTO_INCREMENT,
  created_at DATETIME(6) NOT NULL,
  conversation_id BIGINT NOT NULL,
  role VARCHAR(20) NOT NULL,
  content MEDIUMTEXT NOT NULL,
  citations_json MEDIUMTEXT,
  PRIMARY KEY (id),
  CONSTRAINT fk_messages_conversation_id FOREIGN KEY (conversation_id) REFERENCES conversations (id) ON DELETE CASCADE,
  KEY idx_messages_0 (conversation_id)
);

CREATE TABLE search_history (
  id BIGINT NOT NULL AUTO_INCREMENT,
  created_at DATETIME(6) NOT NULL,
  user_id BIGINT NOT NULL,
  repository_id BIGINT NOT NULL,
  query_text VARCHAR(500) NOT NULL,
  mode VARCHAR(20) NOT NULL,
  result_count INT NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT fk_search_history_user_id FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_search_history_repository_id FOREIGN KEY (repository_id) REFERENCES repositories (id) ON DELETE CASCADE,
  KEY idx_search_history_0 (user_id)
);

CREATE TABLE code_reviews (
  id BIGINT NOT NULL AUTO_INCREMENT,
  created_at DATETIME(6) NOT NULL,
  user_id BIGINT NOT NULL,
  repository_id BIGINT NOT NULL,
  scope VARCHAR(20) NOT NULL,
  target VARCHAR(700),
  branch VARCHAR(200) NOT NULL,
  commit_sha VARCHAR(64),
  status VARCHAR(20) NOT NULL,
  progress INT NOT NULL,
  message VARCHAR(2000),
  use_ai BOOLEAN NOT NULL,
  cancel_requested BOOLEAN NOT NULL,
  active_key VARCHAR(64),
  files_reviewed INT NOT NULL,
  finding_count INT NOT NULL,
  finished_at DATETIME(6),
  PRIMARY KEY (id),
  CONSTRAINT fk_code_reviews_user_id FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_code_reviews_repository_id FOREIGN KEY (repository_id) REFERENCES repositories (id) ON DELETE CASCADE,
  CONSTRAINT uk_code_reviews_active_key UNIQUE (active_key),
  KEY idx_code_reviews_0 (user_id),
  KEY idx_code_reviews_1 (repository_id)
);

CREATE TABLE review_files (
  id BIGINT NOT NULL AUTO_INCREMENT,
  created_at DATETIME(6) NOT NULL,
  review_id BIGINT NOT NULL,
  path VARCHAR(700) NOT NULL,
  content MEDIUMTEXT NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT fk_review_files_review_id FOREIGN KEY (review_id) REFERENCES code_reviews (id) ON DELETE CASCADE,
  KEY idx_review_files_0 (review_id)
);

CREATE TABLE review_findings (
  id BIGINT NOT NULL AUTO_INCREMENT,
  created_at DATETIME(6) NOT NULL,
  review_id BIGINT NOT NULL,
  title VARCHAR(250) NOT NULL,
  severity VARCHAR(20) NOT NULL,
  category VARCHAR(40) NOT NULL,
  file_path VARCHAR(700) NOT NULL,
  start_line INT NOT NULL,
  end_line INT NOT NULL,
  explanation MEDIUMTEXT NOT NULL,
  reasoning MEDIUMTEXT,
  impact MEDIUMTEXT,
  recommendation MEDIUMTEXT NOT NULL,
  original_code MEDIUMTEXT NOT NULL,
  suggested_code MEDIUMTEXT,
  confidence DOUBLE NOT NULL,
  detection_source VARCHAR(10) NOT NULL,
  verification VARCHAR(12) NOT NULL,
  rule_id VARCHAR(60) NOT NULL,
  fingerprint VARCHAR(64) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT fk_review_findings_review_id FOREIGN KEY (review_id) REFERENCES code_reviews (id) ON DELETE CASCADE,
  KEY idx_review_findings_0 (review_id),
  KEY idx_review_findings_1 (fingerprint)
);

CREATE TABLE review_comparisons (
  id BIGINT NOT NULL AUTO_INCREMENT,
  created_at DATETIME(6) NOT NULL,
  user_id BIGINT NOT NULL,
  base_review_id BIGINT NOT NULL,
  head_review_id BIGINT NOT NULL,
  introduced_count INT NOT NULL,
  persisting_count INT NOT NULL,
  resolved_count INT NOT NULL,
  not_reassessed_count INT NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT fk_review_comparisons_user_id FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_review_comparisons_base_review_id FOREIGN KEY (base_review_id) REFERENCES code_reviews (id) ON DELETE CASCADE,
  CONSTRAINT fk_review_comparisons_head_review_id FOREIGN KEY (head_review_id) REFERENCES code_reviews (id) ON DELETE CASCADE,
  KEY idx_review_comparisons_0 (user_id)
);

CREATE TABLE notifications (
  id BIGINT NOT NULL AUTO_INCREMENT,
  created_at DATETIME(6) NOT NULL,
  user_id BIGINT NOT NULL,
  message VARCHAR(500) NOT NULL,
  link VARCHAR(200),
  read_flag BOOLEAN NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT fk_notifications_user_id FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  KEY idx_notifications_0 (user_id)
);
