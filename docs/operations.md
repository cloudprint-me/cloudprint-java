# Public API operations

Generated from the [OpenAPI snapshot](https://github.com/cloudprint-me/cloudprint-java/blob/main/core/src/test/resources/openapi.json).
See the [API guide](https://github.com/cloudprint-me/cloudprint-java/blob/main/docs/reference.md#api-guide) for SDK methods.

| Operation | HTTP request | Authentication | Success |
| --- | --- | --- | --- |
| `revokePartnerAgentEnrollment` | `DELETE /partner-api/v1/accounts/{relationshipId}/agent-enrollments/{enrollmentId}` | Application assertion | 204 |
| `revokePartnerManagedAgent` | `DELETE /partner-api/v1/accounts/{relationshipId}/agents/{agentId}` | Application assertion | 204 |
| `downloadPublicAgentInstaller` | `GET /agent-download-api/v1/installers/{filename}` | Public | 200 |
| `listPublicAgentReleases` | `GET /agent-download-api/v1/releases` | Public | 200 |
| `listAgents` | `GET /api/v1/agents` | Bearer token | 200 |
| `getApiClientContext` | `GET /api/v1/me` | Bearer token | 200 |
| `listPrintJobs` | `GET /api/v1/print-jobs` | Bearer token | 200 |
| `getPrintJob` | `GET /api/v1/print-jobs/{printJobId}` | Bearer token | 200 |
| `listPrinters` | `GET /api/v1/printers` | Bearer token | 200 |
| `listPartnerManagedAccounts` | `GET /partner-api/v1/accounts` | Application assertion | 200 |
| `getPartnerManagedAccount` | `GET /partner-api/v1/accounts/{relationshipId}` | Application assertion | 200 |
| `listPartnerAgentEnrollments` | `GET /partner-api/v1/accounts/{relationshipId}/agent-enrollments` | Application assertion | 200 |
| `getPartnerAgentEnrollment` | `GET /partner-api/v1/accounts/{relationshipId}/agent-enrollments/{enrollmentId}` | Application assertion | 200 |
| `listPartnerManagedAgents` | `GET /partner-api/v1/accounts/{relationshipId}/agents` | Application assertion | 200 |
| `getPartnerUsage` | `GET /partner-api/v1/usage` | Application assertion | 200 |
| `uploadDocument` | `POST /api/v1/documents` | Bearer token | 201 |
| `createPrintJob` | `POST /api/v1/print-jobs` | Bearer token | 201 |
| `createPrintJobFromBase64` | `POST /api/v1/print-jobs/from-base64` | Bearer token | 201 |
| `createPrintJobFromUrl` | `POST /api/v1/print-jobs/from-url` | Bearer token | 201 |
| `issueInstallationAccessToken` | `POST /developer-api/v1/app-installations/{installationId}/access-tokens` | Application assertion | 200 |
| `issueOAuthToken` | `POST /oauth/token` | Client credentials | 200 |
| `createPartnerManagedAccount` | `POST /partner-api/v1/accounts` | Application assertion | 200, 201 |
| `createPartnerAgentEnrollment` | `POST /partner-api/v1/accounts/{relationshipId}/agent-enrollments` | Application assertion | 201 |
| `changePartnerManagedAccountState` | `POST /partner-api/v1/accounts/{relationshipId}/{action}` | Application assertion | 200 |

Snapshot SHA-256 `670f670e21c75ad58d729255a959b0341b19ec06ef373bac7778c1a3db586258`
