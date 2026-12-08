# Roles and privileges

## Roles

Each user account may have more than one role. Privileges are cumulative across assigned roles. Each tenant role grants privileges only within the tenant where it was assigned.

- `SYSTEM_ADMINISTRATOR`
- `TENANT_ADMINISTRATOR`
- `TENANT_LEAVE_MANAGER`
- `TENANT_LEAVE_APPLICANT`
- `TENANT_LEAVE_SELF_MANAGER`

## Privileges

An `x` marks a privilege granted by the role. For tenant roles, “all leave requests” refers to requests within the tenant where the role was assigned.

| Privilege | `SYSTEM_ADMINISTRATOR` | `TENANT_ADMINISTRATOR` | `TENANT_LEAVE_MANAGER` | `TENANT_LEAVE_APPLICANT` | `TENANT_LEAVE_SELF_MANAGER` |
| --- | :---: | :---: | :---: | :---: | :---: |
| Create and delete tenants | x |  |  |  |  |
| Create, modify and delete holiday templates | x |  |  |  |  |
| Assign holiday template to tenant | x | x |  |  |  |
| Create, modify and delete non-tenant user accounts | x |  |  |  |  |
| Create, modify and delete tenant user accounts | x | x |  |  |  |
| Modify tenant settings | x | x |  |  |  |
| Create and view own leave requests | x |  |  | x |  |
| Accept or reject leave request of other user accounts | x |  | x |  |  |
| Accept or reject leave request of own user account | x |  |  |  | x |
| View all leave requests, regardless of state | x | x | x |  |  |
| View all accepted leave requests and tenant-wide leave summaries | x | x | x | x |  |

`TENANT_LEAVE_SELF_MANAGER` can accept or reject their own leave requests. Users with this role also need `TENANT_LEAVE_APPLICANT` to create and view their own leave requests.

`SYSTEM_ADMINISTRATOR` has all privileges, including actions omitted from the table.

## System Privileges
Revisit system privileges in code review when a concrete internal workflow needs elevated access.
