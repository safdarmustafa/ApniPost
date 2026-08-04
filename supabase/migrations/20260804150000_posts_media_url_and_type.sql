-- Convert posts from image-only to media-ready feed columns.
-- Replaces image_url with media_url and adds media_type (default image).
-- Existing rows keep working: rename preserves URLs; media_type defaults to 'image'.

ALTER TABLE public.posts
  RENAME COLUMN image_url TO media_url;

ALTER TABLE public.posts
  ADD COLUMN media_type TEXT NOT NULL DEFAULT 'image';

ALTER TABLE public.posts
  ADD CONSTRAINT posts_media_type_check
  CHECK (media_type IN ('image', 'video', 'gif'));

COMMENT ON COLUMN public.posts.media_url IS
  'Public URL for the post media (image, video, or gif).';

COMMENT ON COLUMN public.posts.media_type IS
  'Media discriminator: image | video | gif. Default image for legacy rows.';
