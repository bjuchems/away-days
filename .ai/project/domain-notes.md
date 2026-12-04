# Domain notes

## Tenants and employees

Each tenant represents one small business. Each user belongs to exactly one tenant. A manager is also an employee. When a manager handles a request on someone else's behalf, the leave belongs to the employee taking it.

## Employee leave and bank holidays

An employee requests **leave**. The employee can see the outcome of that request, earlier requests, and the remaining leave balance for the current year. Approved leave appears on the shared planning calendar.

A **bank holiday** is a date observed in a country or region. An administrator maintains these dates in templates. Each template has a validity period, usually January 1 through December 31. A tenant can use several templates over time, provided their validity periods do not overlap for that tenant. For example, a tenant can have separate templates for two successive calendar years.

## Open product decisions

- **Calendar audience.** Does “everyone” mean everyone in the employee's tenant or everyone using Away Days?
- **Manager authority.** Managers can manage their employees' leave requests. Does managing subordinates also include editing their accounts?
- **Outage export.** Reporting produces an export for one tenant at a time. Does it include the full request history or only current leave information? What information is included for employees with no requests?
