-- Seed organizations
INSERT INTO organizations (name, slug)
VALUES
    ('Acme Engineering', 'acme-eng'),
    ('Nova Labs', 'nova-labs')
ON CONFLICT (slug) DO NOTHING;

-- Seed users (BCrypt hash for demo password: Password123!)
INSERT INTO users (email, full_name, password_hash)
VALUES
    ('alice@acme.dev', 'Alice Carter', '$2a$10$/bnfOAFRSNkBGO.HNZdemeNXFQazuwa6QB1teAjVYej1Uai3y4AkC'),
    ('bob@acme.dev', 'Bob Martinez', '$2a$10$/bnfOAFRSNkBGO.HNZdemeNXFQazuwa6QB1teAjVYej1Uai3y4AkC'),
    ('carol@novalabs.dev', 'Carol Chen', '$2a$10$/bnfOAFRSNkBGO.HNZdemeNXFQazuwa6QB1teAjVYej1Uai3y4AkC')
ON CONFLICT (email) DO NOTHING;

-- Seed organization memberships across roles (OWNER, ADMIN, MEMBER, VIEWER)
INSERT INTO organization_members (organization_id, user_id, role)
SELECT o.id, u.id, v.role
FROM (VALUES
    ('acme-eng',  'alice@acme.dev',     'OWNER'),
    ('acme-eng',  'bob@acme.dev',       'MEMBER'),
    ('acme-eng',  'carol@novalabs.dev', 'VIEWER'),
    ('nova-labs', 'carol@novalabs.dev', 'OWNER'),
    ('nova-labs', 'alice@acme.dev',     'ADMIN'),
    ('nova-labs', 'bob@acme.dev',       'VIEWER')
) AS v(org_slug, user_email, role)
JOIN organizations o ON o.slug = v.org_slug
JOIN users u ON u.email = v.user_email
ON CONFLICT (organization_id, user_id) DO NOTHING;

-- Seed projects
INSERT INTO projects (organization_id, key_code, name, description)
SELECT o.id, v.key_code, v.name, v.description
FROM (VALUES
    ('acme-eng',  'CORE', 'Core Platform', 'Core multi-tenant API and backend services'),
    ('nova-labs', 'WEB',  'Nova Web App',  'Customer-facing web portal and analytics UI')
) AS v(org_slug, key_code, name, description)
JOIN organizations o ON o.slug = v.org_slug
ON CONFLICT (organization_id, key_code) DO NOTHING;

-- Seed 12 sample issues (6 per project)
INSERT INTO issues (
    organization_id,
    project_id,
    issue_number,
    title,
    description,
    status,
    priority,
    reporter_id,
    assignee_id
)
SELECT
    o.id,
    p.id,
    v.issue_number,
    v.title,
    v.description,
    v.status,
    v.priority,
    ur.id,
    ua.id
FROM (VALUES
    -- Acme Engineering / CORE
    ('acme-eng', 'CORE', 1, 'Set up tenant isolation middleware',
     'Extract organization slug from request header and validate membership.',
     'DONE', 'URGENT', 'alice@acme.dev', 'alice@acme.dev'),
    ('acme-eng', 'CORE', 2, 'Implement issue sequence generator per project',
     'Ensure issue_number increments atomically within each project.',
     'IN_REVIEW', 'HIGH', 'alice@acme.dev', 'bob@acme.dev'),
    ('acme-eng', 'CORE', 3, 'Add optimistic locking error handler',
     'Return HTTP 409 Conflict when stale issue version is submitted.',
     'IN_PROGRESS', 'HIGH', 'bob@acme.dev', 'bob@acme.dev'),
    ('acme-eng', 'CORE', 4, 'Build CSV export for project backlog',
     'Allow admins and members to export filtered issues as CSV.',
     'TODO', 'MEDIUM', 'alice@acme.dev', 'bob@acme.dev'),
    ('acme-eng', 'CORE', 5, 'Audit log pagination endpoint',
     'Expose keyset-paginated activity history for each issue.',
     'TODO', 'LOW', 'bob@acme.dev', NULL),
    ('acme-eng', 'CORE', 6, 'Rate limit webhook deliveries per tenant',
     'Protect downstream endpoints from burst traffic.',
     'BACKLOG', 'MEDIUM', 'alice@acme.dev', NULL),

    -- Nova Labs / WEB
    ('nova-labs', 'WEB', 1, 'Design organization switcher dropdown',
     'Allow users belonging to multiple organizations to switch active context.',
     'DONE', 'HIGH', 'carol@novalabs.dev', 'carol@novalabs.dev'),
    ('nova-labs', 'WEB', 2, 'Implement Kanban board drag-and-drop',
     'Persist column status transitions and optimistic version updates.',
     'IN_PROGRESS', 'URGENT', 'carol@novalabs.dev', 'alice@acme.dev'),
    ('nova-labs', 'WEB', 3, 'Add keyboard shortcuts for quick issue creation',
     'Support pressing "c" anywhere on the board to open creation modal.',
     'IN_REVIEW', 'MEDIUM', 'alice@acme.dev', 'carol@novalabs.dev'),
    ('nova-labs', 'WEB', 4, 'Display assignee avatars and priority badges',
     'Render compact visual indicators on issue cards.',
     'TODO', 'LOW', 'carol@novalabs.dev', 'alice@acme.dev'),
    ('nova-labs', 'WEB', 5, 'Filter board by status and assignee',
     'Sync active filter query params with browser URL.',
     'BACKLOG', 'MEDIUM', 'alice@acme.dev', NULL),
    ('nova-labs', 'WEB', 6, 'Accessibility pass on issue detail drawer',
     'Verify focus trapping and ARIA labels across interactive controls.',
     'BACKLOG', 'HIGH', 'carol@novalabs.dev', NULL)
) AS v(org_slug, project_key, issue_number, title, description, status, priority, reporter_email, assignee_email)
JOIN organizations o ON o.slug = v.org_slug
JOIN projects p ON p.organization_id = o.id AND p.key_code = v.project_key
JOIN users ur ON ur.email = v.reporter_email
LEFT JOIN users ua ON ua.email = v.assignee_email
ON CONFLICT (project_id, issue_number) DO NOTHING;

-- Seed initial activity log entries idempotently
INSERT INTO issue_activity_logs (issue_id, actor_id, action_type, old_value, new_value)
SELECT i.id, u.id, v.action_type, v.old_value, v.new_value
FROM (VALUES
    ('acme-eng',  'CORE', 1, 'alice@acme.dev',     'ISSUE_CREATED',  NULL,          'BACKLOG'),
    ('acme-eng',  'CORE', 1, 'alice@acme.dev',     'STATUS_CHANGED', 'BACKLOG',     'DONE'),
    ('acme-eng',  'CORE', 2, 'alice@acme.dev',     'ISSUE_CREATED',  NULL,          'BACKLOG'),
    ('acme-eng',  'CORE', 2, 'bob@acme.dev',       'STATUS_CHANGED', 'IN_PROGRESS', 'IN_REVIEW'),
    ('acme-eng',  'CORE', 3, 'bob@acme.dev',       'ISSUE_CREATED',  NULL,          'BACKLOG'),
    ('acme-eng',  'CORE', 3, 'bob@acme.dev',       'STATUS_CHANGED', 'TODO',        'IN_PROGRESS'),
    ('acme-eng',  'CORE', 4, 'alice@acme.dev',     'ISSUE_CREATED',  NULL,          'TODO'),
    ('acme-eng',  'CORE', 5, 'bob@acme.dev',       'ISSUE_CREATED',  NULL,          'TODO'),
    ('acme-eng',  'CORE', 6, 'alice@acme.dev',     'ISSUE_CREATED',  NULL,          'BACKLOG'),
    ('nova-labs', 'WEB',  1, 'carol@novalabs.dev', 'ISSUE_CREATED',  NULL,          'BACKLOG'),
    ('nova-labs', 'WEB',  1, 'carol@novalabs.dev', 'STATUS_CHANGED', 'IN_REVIEW',   'DONE'),
    ('nova-labs', 'WEB',  2, 'carol@novalabs.dev', 'ISSUE_CREATED',  NULL,          'TODO'),
    ('nova-labs', 'WEB',  2, 'alice@acme.dev',     'STATUS_CHANGED', 'TODO',        'IN_PROGRESS'),
    ('nova-labs', 'WEB',  3, 'alice@acme.dev',     'ISSUE_CREATED',  NULL,          'TODO'),
    ('nova-labs', 'WEB',  4, 'carol@novalabs.dev', 'ISSUE_CREATED',  NULL,          'TODO'),
    ('nova-labs', 'WEB',  5, 'alice@acme.dev',     'ISSUE_CREATED',  NULL,          'BACKLOG'),
    ('nova-labs', 'WEB',  6, 'carol@novalabs.dev', 'ISSUE_CREATED',  NULL,          'BACKLOG')
) AS v(org_slug, project_key, issue_number, actor_email, action_type, old_value, new_value)
JOIN organizations o ON o.slug = v.org_slug
JOIN projects p ON p.organization_id = o.id AND p.key_code = v.project_key
JOIN issues i ON i.project_id = p.id AND i.issue_number = v.issue_number
JOIN users u ON u.email = v.actor_email
WHERE NOT EXISTS (
    SELECT 1
    FROM issue_activity_logs l
    WHERE l.issue_id = i.id
      AND l.action_type = v.action_type
      AND COALESCE(l.old_value, '') = COALESCE(v.old_value, '')
      AND COALESCE(l.new_value, '') = COALESCE(v.new_value, '')
);
