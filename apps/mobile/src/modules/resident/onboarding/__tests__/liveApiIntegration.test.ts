import http from 'http';
import { ResidentOnboardingApiSource } from '../data/residentOnboarding.apiSource';

function nodeHttpFetch(urlStr: string, options: any = {}): Promise<any> {
  return new Promise((resolve, reject) => {
    const url = new URL(urlStr);
    const req = http.request(
      {
        hostname: url.hostname,
        port: url.port,
        path: url.pathname + url.search,
        method: options.method || 'GET',
        headers: options.headers || {},
      },
      (res) => {
        let data = '';
        res.on('data', (chunk) => (data += chunk));
        res.on('end', () => {
          resolve({
            ok: (res.statusCode ?? 200) >= 200 && (res.statusCode ?? 200) < 300,
            status: res.statusCode ?? 200,
            statusText: res.statusMessage ?? 'OK',
            headers: {
              get: (h: string) => res.headers[h.toLowerCase()],
            },
            json: async () => JSON.parse(data),
            text: async () => data,
          });
        });
      }
    );
    req.on('error', reject);
    if (options.body) {
      req.write(options.body);
    }
    req.end();
  });
}

describe('Live Backend Integration Test', () => {
  beforeAll(() => {
    // Ensure real HTTP fetch connects to the live Spring Boot backend
    global.fetch = nodeHttpFetch as any;
  });

  it('connects to real running backend and retrieves PostgreSQL data', async () => {
    const apiSource = new ResidentOnboardingApiSource();
    const societies = await apiSource.searchSocieties('Green');

    expect(Array.isArray(societies)).toBe(true);
    expect(societies.length).toBeGreaterThanOrEqual(1);

    const greenwood = societies.find((s) => s.name === 'Greenwood Heights');
    expect(greenwood).toBeDefined();
    expect(greenwood?.city).toBe('Pune');
    expect(greenwood?.state).toBe('Maharashtra');
    expect(greenwood?.totalUnits).toBe(180);
    expect(greenwood?.isVerified).toBe(true);
  });
});
