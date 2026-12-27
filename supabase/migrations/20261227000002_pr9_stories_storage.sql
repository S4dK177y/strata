-- PR 9: Strictly additive Supabase Storage bucket & RLS policies for Stories media.
-- Zero modifications to existing user tables or financial rows.

INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES (
  'stories-media',
  'stories-media',
  true,
  5242880,
  ARRAY['image/jpeg', 'image/png', 'image/webp', 'image/avif']::text[]
)
ON CONFLICT (id) DO UPDATE
SET
  public = EXCLUDED.public,
  file_size_limit = EXCLUDED.file_size_limit,
  allowed_mime_types = EXCLUDED.allowed_mime_types;

DROP POLICY IF EXISTS stories_media_select_public ON storage.objects;
CREATE POLICY stories_media_select_public
  ON storage.objects
  FOR SELECT
  TO anon, authenticated
  USING (bucket_id = 'stories-media');

DROP POLICY IF EXISTS stories_media_insert_admin ON storage.objects;
CREATE POLICY stories_media_insert_admin
  ON storage.objects
  FOR INSERT
  TO authenticated
  WITH CHECK (
    bucket_id = 'stories-media'
    AND (SELECT private.is_admin())
    AND (SELECT private.is_session_mfa_allowed())
  );

DROP POLICY IF EXISTS stories_media_update_admin ON storage.objects;
CREATE POLICY stories_media_update_admin
  ON storage.objects
  FOR UPDATE
  TO authenticated
  USING (
    bucket_id = 'stories-media'
    AND (SELECT private.is_admin())
    AND (SELECT private.is_session_mfa_allowed())
  )
  WITH CHECK (
    bucket_id = 'stories-media'
    AND (SELECT private.is_admin())
    AND (SELECT private.is_session_mfa_allowed())
  );

DROP POLICY IF EXISTS stories_media_delete_admin ON storage.objects;
CREATE POLICY stories_media_delete_admin
  ON storage.objects
  FOR DELETE
  TO authenticated
  USING (
    bucket_id = 'stories-media'
    AND (SELECT private.is_admin())
    AND (SELECT private.is_session_mfa_allowed())
  );
