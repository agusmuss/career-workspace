# API error responses

Application validation errors and missing resources use a shared JSON response.
The HTTP status matches the `status` field. `fieldErrors` is always an object;
it is empty when an error is not associated with a particular form field.

## Validation error: 400 Bad Request

For example, a POST request with a blank company produces:

```json
{
  "status": 400,
  "message": "Please check the application details.",
  "path": "/api/applications",
  "fieldErrors": {
    "company": "Company is required."
  }
}
```

Missing required fields and values exceeding their length limits are reported
by field name: `company`, `position`, `status`, `appliedDate`, or `notes`.
Malformed JSON, invalid enum values and invalid dates return a readable general
message with an empty `fieldErrors` object. A non-numeric ID returns a 400 response
with an `id` field error.

## Missing application: 404 Not Found

GET, PUT and DELETE requests for an application that does not exist produce:

```json
{
  "status": 404,
  "message": "Application not found.",
  "path": "/api/applications/999999",
  "fieldErrors": {}
}
```

A missing endpoint also uses this structure, with the message `Endpoint not found.`
Successful DELETE requests still return 204 with an empty body.

## Job discovery

`GET /api/jobs` and `GET /api/jobs/countries` support job discovery through Himalayas and Arbeitnow.
Search filter errors use the same 400 format, with filter names in `fieldErrors`.
Source failures return 502 or 503 in the same structure. A rate-limited source
adds a `Retry-After` header to the 503 response. See [JOB_DISCOVERY.md](JOB_DISCOVERY.md)
for parameters, page filtering, cache behavior and real API testing.

Discovery results use ten matching jobs per results page. The source page size
does not determine the displayed page size. Continue a pending 200 response with
`pageReady: false` using its `searchId` and the same `page`; surplus matches are
retained for later result pages. A finished page has `pageReady: true` and
`nextPage` is the next logical result page or null. A search session that has
expired returns the common JSON format with status 409.

## Frontend behavior

`src/api.ts` turns failed HTTP responses into an `ApiError` containing the status,
message, path and field errors. Forms display the message and associate field errors
with their inputs. List loading and deletion show the same backend message in their
error areas. Form values remain available after an unsuccessful save.

Non-JSON proxy responses and network failures have readable fallback messages.
The API client takes the status from the HTTP response and accepts only text values
for individual field errors.

After changing source files, rebuild the Docker images from the project root:

```powershell
docker compose up --build -d --wait
```
