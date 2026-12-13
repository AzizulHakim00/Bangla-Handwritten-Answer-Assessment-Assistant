# Database Schema

| Collection | Purpose | Invariant to check |
|---|---|---|
| workspaces | Tenant header and version | One current version per tenant |
| exams | Exam settings and maxima | Unique exam reference in tenant |
| rubric_versions | Published criteria | Signature verified and selected version retained |
| scripts | Assignments, answers, reviews and approvals | Preserve revision chain and file digest |
| assessment_jobs | Processing state, input and leases | Retry same input under same operation key |
| audit_events | History | Ordered by tenant and position |

Partition rows contain _id, tenant, position and record. Preserve the tenant/position indexes. Use a replica set for transactions. Application validation and version checks cover normal writes. Independent DB schema validation, immutable audit storage and direct-write prevention need operator enforcement. Avoid large aggregate workspaces on standalone deployments.
