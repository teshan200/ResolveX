-- Every form now has a required feedback question. Drafts get it here, at the end. Published and retired versions
-- are left as they were (a published version never changes); they get it when the form is next edited.
UPDATE form_versions
SET questions = questions
  || '[{"id":"feedback","type":"feedback","text":"Your feedback","required":true,"options":[]}]'::jsonb
WHERE state = 'DRAFT'
  AND NOT questions @> '[{"type":"feedback"}]'::jsonb;
