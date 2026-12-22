export type Status = 'ACTIVE' | 'INACTIVE';

/** The envelope of every successful answer of the backend. */
export interface ApiResult<T> {
  success: boolean;
  message: string;
  data: T;
  timestamp: string;
}

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}