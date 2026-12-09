-- ---------------------------------------------------------------------------
-- 비전 AI 주차·차량 관리 시스템 : 데이터베이스와 전용 계정 생성
-- 실행: psql -U postgres -f 07_database/01_create_database.sql
-- 주의: 이 파일만 postgres 관리자 계정으로 실행한다.
-- ---------------------------------------------------------------------------

-- 업무용 계정을 만든다. 운영에서는 반드시 비밀번호를 변경한다.
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'parking') THEN
        CREATE ROLE parking WITH LOGIN PASSWORD 'parking1234';
    END IF;
END
$$;

-- 데이터베이스를 만든다. 한글 정렬과 비교를 위해 UTF8을 사용한다.
SELECT 'CREATE DATABASE parking_db OWNER parking ENCODING ''UTF8'''
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'parking_db')
\gexec

-- 접속 권한을 부여한다.
GRANT ALL PRIVILEGES ON DATABASE parking_db TO parking;
