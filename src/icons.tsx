const paths = {
  chat: 'M21 11.5a7.5 7.5 0 0 1-7.5 7.5H8l-5 3v-6a7.5 7.5 0 0 1 6-12h4.5a7.5 7.5 0 0 1 7.5 7.5Z',
  file: 'M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8Zm0 0v6h6M8 13h8m-8 4h6',
  tasks: 'M9 12l2 2 4-4M5 3h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2Z',
  calendar: 'M8 2v4m8-4v4M3 10h18M5 4h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2Z',
  cap: 'm2 8 10-5 10 5-10 5-10-5Zm4 2v6c3 4 9 4 12 0v-6m4-2v8',
  plus: 'M12 5v14M5 12h14',
  user: 'M20 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2m12-14a4 4 0 1 1-8 0 4 4 0 0 1 8 0Z',
  down: 'm6 9 6 6 6-6',
  arrow: 'M4 12h15m-6-6 6 6-6 6',
  external: 'M13 5h6v6m0-6-8 8M10 5H5v14h14v-5',
  send: 'm22 2-7 20-4-9-9-4 20-7ZM22 2 11 13',
  search: 'm21 21-4.3-4.3M19 11a8 8 0 1 1-16 0 8 8 0 0 1 16 0Z',
  check: 'm5 12 4 4L19 6',
  lock: 'M7 10V7a5 5 0 1 1 10 0v3M5 10h14v11H5z',
  back: 'M20 12H5m6-6-6 6 6 6',
  pin: 'M6 3h12l-2 2v6l3 4v2H5v-2l3-4V5Zm6 14v5',
  clock: 'M12 7v5l3 2m7-2a10 10 0 1 1-20 0 10 10 0 0 1 20 0Z',
} as const

export type IconName = keyof typeof paths

export function Icon({ name, size = 20 }: { name: IconName; size?: number }) {
  return <svg aria-hidden="true" width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.65" strokeLinecap="round" strokeLinejoin="round"><path d={paths[name]} /></svg>
}

export function Mark({ className = '' }: { className?: string }) {
  return <span className={'mark ' + className}><svg aria-hidden="true" viewBox="0 0 24 24" fill="currentColor"><path d="M12 1c1.1 7 4 9.9 11 11-7 1.1-9.9 4-11 11C10.9 16 8 13.1 1 12 8 10.9 10.9 8 12 1Z" /></svg></span>
}
