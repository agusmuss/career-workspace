export type ApplicationStatus =
  | 'APPLIED'
  | 'INTERVIEW'
  | 'OFFER'
  | 'REJECTED'

export type JobApplication = {
  id: number
  company: string
  position: string
  status: ApplicationStatus
  appliedDate: string
  notes: string | null
}

export type CreateJobApplicationRequest = {
  company: string
  position: string
  status: ApplicationStatus
  appliedDate: string
  notes: string | null
}

export type UpdateJobApplicationRequest = {
  company: string
  position: string
  status: ApplicationStatus
  appliedDate: string
  notes: string | null
}

export type ApiErrorResponse = {
  status: number
  message: string
  path: string
  fieldErrors: Record<string, string>
}

export type JobRegion = 'ANYWHERE' | 'EUROPE' | 'ASIA' | 'AFRICA' | 'NORTH_AMERICA' | 'SOUTH_AMERICA' | 'OCEANIA' | 'ANTARCTICA'
export type WorkArrangement = 'REMOTE' | 'NON_REMOTE' | 'ANY'

export type JobSearchFilters = {
  keywords: string
  region: JobRegion
  country: string
  seniority: string
  updatedWithinDays: number
  page: number
  titleOnly: boolean
  excludeAiTraining: boolean
  workArrangement: WorkArrangement
}

export type JobCountryOption = {
  code: string
  name: string
  european: boolean
  regions: JobRegion[]
}

export type JobPosting = {
  id: string
  title: string
  company: string
  excerpt: string
  employmentType: string
  seniority: string[]
  countries: string[]
  timezones: number[]
  sourceUpdatedAt: string | null
  expiresAt: string | null
  url: string
  source: string
  sourceUrl: string
  workArrangement: Exclude<WorkArrangement, 'ANY'>
  location: string
}

export type JobSearchResult = {
  jobs: JobPosting[]
  page: number
  scannedCount: number
  hasNextPage: boolean
  fetchedAt: string
  lastPage: number
  nextPage: number | null
  searchId: string | null
  pageReady: boolean
}
