# Domain notes

## Tenants and employees

Each tenant represents one small business. Each user belongs to exactly one tenant. A manager is also an employee. A manager with the appropriate privilege can add a subordinate employee in the Holiday UI, including someone who cannot use an internet client. When a manager enters or manages leave on that employee's behalf, the leave belongs to the employee taking it.

## Employee leave and bank holidays

An employee requests **leave**. The employee can see the outcome of that request, earlier requests, and the remaining leave balance for the current year. Initially, the shared calendar shows every user all approved leave for their own tenant.

A **bank holiday** is a date observed in a country or region. An administrator maintains these dates in templates. Each template has a validity period, usually January 1 through December 31. A tenant can use several templates over time, provided their validity periods do not overlap for that tenant. For example, a tenant can have separate templates for two successive calendar years.

## Outage export

Each spreadsheet covers one tenant and one year. It has one row per employee, including employees with no approved leave, and one column per day of the year. Each cell indicates whether that employee has approved leave on that day.
