-- ResolveX staff (super admins) belong to one special company that is not a customer.
ALTER TABLE tenants ADD COLUMN platform BOOLEAN NOT NULL DEFAULT FALSE;
CREATE UNIQUE INDEX uq_tenants_one_platform ON tenants (platform) WHERE platform;
