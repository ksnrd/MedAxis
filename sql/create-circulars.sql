-- MedAxis Circulars and Notices
-- Run this script in Supabase SQL Editor before using Manage Circulars.

CREATE TABLE IF NOT EXISTS public.circulars (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    title TEXT NOT NULL,
    message TEXT NOT NULL,
    image_url TEXT,
    image_path TEXT,
    expiry_date DATE,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_by UUID NOT NULL REFERENCES auth.users(id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_circulars_created_at
    ON public.circulars (created_at DESC);

CREATE INDEX IF NOT EXISTS idx_circulars_active_expiry
    ON public.circulars (is_active, expiry_date);

ALTER TABLE public.circulars ENABLE ROW LEVEL SECURITY;

GRANT SELECT, INSERT, DELETE ON public.circulars TO authenticated;

DROP POLICY IF EXISTS "Authenticated users can read circulars" ON public.circulars;
CREATE POLICY "Authenticated users can read circulars"
    ON public.circulars FOR SELECT TO authenticated
    USING (TRUE);

DROP POLICY IF EXISTS "Users can publish circulars" ON public.circulars;
CREATE POLICY "Users can publish circulars"
    ON public.circulars FOR INSERT TO authenticated
    WITH CHECK (auth.uid() = created_by);

DROP POLICY IF EXISTS "Creators can delete their circulars" ON public.circulars;
CREATE POLICY "Creators can delete their circulars"
    ON public.circulars FOR DELETE TO authenticated
    USING (auth.uid() = created_by);

-- Public bucket allows images attached to published notices to display on Home.
INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES (
    'circular-images',
    'circular-images',
    TRUE,
    5242880,
    ARRAY['image/png', 'image/jpeg', 'image/webp', 'image/gif']
)
ON CONFLICT (id) DO UPDATE
SET public = EXCLUDED.public,
    file_size_limit = EXCLUDED.file_size_limit,
    allowed_mime_types = EXCLUDED.allowed_mime_types;

DROP POLICY IF EXISTS "Users can upload their circular images" ON storage.objects;
CREATE POLICY "Users can upload their circular images"
    ON storage.objects FOR INSERT TO authenticated
    WITH CHECK (
        bucket_id = 'circular-images'
        AND (storage.foldername(name))[1] = auth.uid()::TEXT
    );

DROP POLICY IF EXISTS "Users can delete their circular images" ON storage.objects;
CREATE POLICY "Users can delete their circular images"
    ON storage.objects FOR DELETE TO authenticated
    USING (
        bucket_id = 'circular-images'
        AND (storage.foldername(name))[1] = auth.uid()::TEXT
    );

DROP POLICY IF EXISTS "Authenticated users can list circular images" ON storage.objects;
CREATE POLICY "Authenticated users can list circular images"
    ON storage.objects FOR SELECT TO authenticated
    USING (bucket_id = 'circular-images');

-- Note: any authenticated staff user can currently publish a circular.
-- Restrict publishing/deletion to an Administrator role when MedAxis RBAC is added.
