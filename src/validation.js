import { badRequest } from './errors.js';

// Keeps every total far below Number.MAX_SAFE_INTEGER.
const MAX_INT = 1_000_000_000;

export function requireBody(body) {
  if (body === null || typeof body !== 'object' || Array.isArray(body)) {
    throw badRequest('Request body must be a JSON object');
  }
  return body;
}

export function requireString(body, field) {
  const v = body[field];
  // PostgreSQL text cannot hold NUL.
  if (typeof v !== 'string' || v.trim() === '' || v.includes('\0')) {
    throw badRequest(`${field} must be a non-empty string`);
  }
  return v;
}

export function requireInt(body, field, min, max = MAX_INT) {
  const v = body[field];
  if (!Number.isInteger(v) || v < min) {
    throw badRequest(`${field} must be an integer >= ${min}`);
  }
  if (v > max) throw badRequest(`${field} must be an integer <= ${max}`);
  return v;
}

// Any integer is accepted: an id that does not exist is a 404, not a 400.
export function requireId(body, field) {
  return requireInt(body, field, Number.MIN_SAFE_INTEGER, Number.MAX_SAFE_INTEGER);
}

export function requireOneOf(body, field, values) {
  const v = body[field];
  if (!values.includes(v)) throw badRequest(`${field} must be one of ${values.join(', ')}`);
  return v;
}

// A date (midnight UTC) or a date and time with its zone.
const ISO_DATE = /^\d{4}-\d{2}-\d{2}(T\d{2}:\d{2}(:\d{2}(\.\d+)?)?(Z|[+-]\d{2}:\d{2}))?$/;

export function requireDate(body, field) {
  const v = body[field];
  const date = new Date(typeof v === 'string' && ISO_DATE.test(v) ? v : NaN);
  if (Number.isNaN(date.getTime())) throw badRequest(`${field} must be an ISO date`);
  return date;
}

// Runs a require* check only if the field is present.
export function optional(check, body, field, dflt, ...args) {
  return body[field] === undefined || body[field] === null ? dflt : check(body, field, ...args);
}

// Integer from the query string.
export function queryInt(query, field, dflt, min, max) {
  if (query[field] === undefined) return dflt;
  const v = /^\d+$/.test(query[field]) ? Number(query[field]) : NaN;
  return requireInt({ [field]: v }, field, min, max);
}
