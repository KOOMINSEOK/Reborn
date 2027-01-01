-- reborn-dev 전용. 운영용 Flyway 경로에 넣지 않는다.
-- Ktor는 테이블 소유자로 접속하며 앱은 Supabase Auth와 서명된 Storage 요청만 사용한다.
revoke create on schema public from public, anon, authenticated;
revoke all privileges on all tables in schema public from public, anon, authenticated;
revoke all privileges on all sequences in schema public from public, anon, authenticated;

do $$
declare
    item record;
begin
    for item in select tablename from pg_tables where schemaname = 'public' loop
        execute format('alter table public.%I enable row level security', item.tablename);
    end loop;
    for item in
        select oid::regprocedure as signature from pg_proc
        where pronamespace = 'public'::regnamespace and prorettype = 'trigger'::regtype
    loop
        execute format('revoke execute on function %s from public, anon, authenticated', item.signature);
    end loop;
end $$;

-- 이후 postgres가 만드는 테이블과 시퀀스에 자동으로 API 권한이 부여되지 않게 한다.
alter default privileges for role postgres in schema public revoke all on tables from public, anon, authenticated;
alter default privileges for role postgres in schema public revoke all on sequences from public, anon, authenticated;
alter default privileges for role postgres in schema public revoke execute on functions from anon, authenticated;
