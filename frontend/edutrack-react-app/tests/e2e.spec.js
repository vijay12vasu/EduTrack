import { test, expect } from '@playwright/test';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { execFileSync } from 'node:child_process';

const GATEWAY_URL = 'http://127.0.0.1:8080';
const MONGO_URI = process.env.MONGODB_URI || 'mongodb://localhost:27017/edutrack';
const UPLOADS_DIR = path.resolve(process.cwd(), '..', '..', 'backend', 'activity-service', 'uploads');

const ts = Date.now();
const password = 'E2ePassword123!';
const studentName = `Student E2E ${ts}`;
const studentEmail = `e2e.student.${ts}@example.test`;
const adminEmail = `e2e.admin.${ts}@example.test`;
const facultyEmail = `e2e.faculty.${ts}@example.test`;
const employerEmail = `e2e.employer.${ts}@example.test`;
const techTitle = `E2E Tech Achievement ${ts}`;
const researchTitle = `E2E Research Achievement ${ts}`;

let pdfPath = '';

async function apiJson(method, url, body, token) {
  const headers = { 'Content-Type': 'application/json' };
  if (token) headers.Authorization = `Bearer ${token}`;
  const res = await fetch(url, {
    method,
    headers,
    body: body ? JSON.stringify(body) : undefined,
  });
  const text = await res.text();
  return { status: res.status, data: text ? JSON.parse(text) : null };
}

function attachDiagnostics(page) {
  const consoleErrors = [];
  const pageErrors = [];
  const apiErrors = [];

  page.on('console', (msg) => {
    if (msg.type() === 'error') {
      consoleErrors.push(msg.text());
    }
  });
  page.on('pageerror', (err) => {
    pageErrors.push(err.message);
  });
  page.on('response', (res) => {
    if (res.url().includes('/api/') && res.status() >= 400) {
      apiErrors.push(`${res.status()} ${res.url()}`);
    }
  });

  return {
    assertClean() {
      expect(consoleErrors, `Console errors: ${consoleErrors.join('; ')}`).toEqual([]);
      expect(pageErrors, `Page errors: ${pageErrors.join('; ')}`).toEqual([]);
      expect(apiErrors, `Unexpected 4xx/5xx API responses: ${apiErrors.join('; ')}`).toEqual([]);
    },
  };
}

async function loginViaUi(page, email) {
  await page.goto('/login');
  await page.fill('input[type="email"]', email);
  await page.fill('input[type="password"]', password);
  await page.click('button[type="submit"]');
}

test.describe.serial('EduTrack Full 4-Role Browser E2E Suite', () => {
  test.beforeAll(async () => {
    // Generate minimal valid PDF in OS temp directory
    pdfPath = path.join(os.tmpdir(), `edutrack-e2e-${ts}.pdf`);
    const minimalPdf =
      '%PDF-1.4\n' +
      '1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj\n' +
      '2 0 obj<</Type/Pages/Count 1/Kids[3 0 R]>>endobj\n' +
      '3 0 obj<</Type/Page/MediaBox[0 0 200 200]/Parent 2 0 R>>endobj\n' +
      'xref\n0 4\n0000000000 65535 f \n0000000009 00000 n \n0000000054 00000 n \n0000000105 00000 n \n' +
      'trailer<</Size 4/Root 1 0 R>>\nstartxref\n175\n%%EOF\n';
    fs.writeFileSync(pdfPath, minimalPdf, 'ascii');

    // Bootstrap ephemeral Admin via public registration + mongosh role promotion, then provision Faculty & Employer
    const regAdmin = await apiJson('POST', `${GATEWAY_URL}/api/auth/register`, {
      fullName: `Admin E2E ${ts}`,
      email: adminEmail,
      password,
    });
    expect(regAdmin.status).toBe(201);

    execFileSync(
      'mongosh',
      [MONGO_URI, '--quiet', '--eval', `db.users.updateOne({email: '${adminEmail}'}, {$set: {role: 'ADMIN'}});`],
      { stdio: 'pipe' }
    );

    const loginAdmin = await apiJson('POST', `${GATEWAY_URL}/api/auth/login`, {
      email: adminEmail,
      password,
    });
    expect(loginAdmin.status).toBe(200);
    const adminToken = loginAdmin.data.accessToken;

    const createFac = await apiJson(
      'POST',
      `${GATEWAY_URL}/api/users/admin/create`,
      { fullName: `Faculty E2E ${ts}`, email: facultyEmail, password, role: 'FACULTY' },
      adminToken
    );
    expect(createFac.status).toBe(201);

    const createEmp = await apiJson(
      'POST',
      `${GATEWAY_URL}/api/users/admin/create`,
      { fullName: `Employer E2E ${ts}`, email: employerEmail, password, role: 'EMPLOYER' },
      adminToken
    );
    expect(createEmp.status).toBe(201);
  });

  test.afterAll(async () => {
    if (pdfPath && fs.existsSync(pdfPath)) {
      fs.unlinkSync(pdfPath);
    }

    // Clean up ephemeral test records and uploaded files created during this E2E run
    const cleanupJs = `
      const emails = ['${studentEmail}', '${adminEmail}', '${facultyEmail}', '${employerEmail}'];
      const stu = db.users.findOne({ email: '${studentEmail}' });
      if (stu) {
        const stuId = stu._id.toString();
        const acts = db.activities.find({ studentId: stuId }).toArray();
        const fileIds = acts.map(a => a.certificateReference).filter(Boolean);
        db.activities.deleteMany({ studentId: stuId });
        db.stored_files.deleteMany({ ownerId: stuId });
        print('FILE_IDS:' + JSON.stringify(fileIds));
      }
      db.users.deleteMany({ email: { $in: emails } });
    `;
    try {
      const out = execFileSync('mongosh', [MONGO_URI, '--quiet', '--eval', cleanupJs], { encoding: 'utf8' });
      const match = out.match(/FILE_IDS:(\[.*\])/);
      if (match) {
        for (const fid of JSON.parse(match[1])) {
          const uploadedPath = path.join(UPLOADS_DIR, fid);
          if (fs.existsSync(uploadedPath)) fs.unlinkSync(uploadedPath);
        }
      }
    } catch {
      // Best-effort cleanup
    }
  });

  test('1. Student registration, dashboard load, PDF upload, and 2 activity submissions', async ({ page }) => {
    const diag = attachDiagnostics(page);

    await page.goto('/register');
    await page.fill('input[placeholder="e.g. John Doe"]', studentName);
    await page.fill('input[type="email"]', studentEmail);
    await page.fill('input[placeholder="Minimum 8 characters"]', password);
    await page.fill('input[placeholder="Re-enter your password"]', password);
    await page.click('button[type="submit"]');

    await expect(page).toHaveURL(/.*\/student\/dashboard/);
    await expect(page.getByText(`Welcome back, Student`)).toBeVisible();

    // Submit Achievement #1 (Technical)
    await page.goto('/student/add-achievement');
    await page.fill('input[placeholder*="National Hackathon"]', techTitle);
    await page.locator('select').selectOption('Technical');
    await page.fill('input[type="date"]', '2026-10-10');
    await page.fill('textarea', 'Won regional technical hackathon.');
    await page.setInputFiles('input[type="file"]', pdfPath);
    await page.click('button[type="submit"]');
    await expect(page.locator('input[placeholder*="National Hackathon"]')).toHaveValue('');
    await expect(page.getByText('Achievement submitted successfully').first()).toBeVisible();

    // Submit Achievement #2 (Research)
    await page.fill('input[placeholder*="National Hackathon"]', researchTitle);
    await page.locator('select').selectOption('Research');
    await page.fill('input[type="date"]', '2026-10-11');
    await page.fill('textarea', 'Published IEEE student paper.');
    await page.setInputFiles('input[type="file"]', pdfPath);
    await page.click('button[type="submit"]');
    await expect(page.locator('input[placeholder*="National Hackathon"]')).toHaveValue('');

    await page.goto('/student/my-activities');
    await expect(page.getByText(techTitle)).toBeVisible();
    await expect(page.getByText(researchTitle)).toBeVisible();

    diag.assertClean();
  });

  test('2. Faculty certificate viewer, approve #1, reject #2 with modal remarks, and verified records', async ({ page }) => {
    const diag = attachDiagnostics(page);

    await loginViaUi(page, facultyEmail);
    await expect(page).toHaveURL(/.*\/faculty\/dashboard/);

    await page.goto('/faculty/pending-verification');
    await expect(page.getByText(techTitle)).toBeVisible();
    await expect(page.getByText(researchTitle)).toBeVisible();

    // Open CertificateViewerModal on #1 and confirm authenticated preview loads
    const techCard = page.locator('div.rounded-2xl', { hasText: techTitle }).first();
    await techCard.getByRole('button', { name: 'View Proof' }).click();
    await expect(page.getByRole('heading', { name: 'Document Preview' })).toBeVisible();
    await expect(page.locator('object[title="Certificate Viewer"]')).toBeVisible();
    await page.getByRole('button', { name: 'Close Viewer' }).click();

    // Approve #1
    await techCard.getByRole('button', { name: 'Approve' }).click();
    await expect(page.getByText(techTitle)).toBeHidden();

    // Reject #2 via Rejection Modal
    const researchCard = page.locator('div.rounded-2xl', { hasText: researchTitle }).first();
    await researchCard.locator('button[title="Reject"]').click();
    await expect(page.getByRole('heading', { name: 'Reject Verification' })).toBeVisible();
    await page.fill('textarea[placeholder*="illegible"]', 'Please attach signed certificate.');
    await page.getByRole('button', { name: 'Confirm Rejection' }).click();
    await expect(page.getByText(researchTitle)).toBeHidden();

    // Verify both appear in Verified Records
    await page.goto('/faculty/verified-records');
    await expect(page.getByText(techTitle)).toBeVisible();
    await expect(page.getByText(researchTitle)).toBeVisible();

    diag.assertClean();
  });

  test('3. Student sees Verified/Rejected remarks, live ML AI Score, and PDF report download', async ({ page }) => {
    const diag = attachDiagnostics(page);

    await loginViaUi(page, studentEmail);
    await expect(page).toHaveURL(/.*\/student\/dashboard/);

    await page.goto('/student/my-activities');
    const techRow = page.locator('tr', { hasText: techTitle });
    const researchRow = page.locator('tr', { hasText: researchTitle });
    await expect(techRow.getByText('Verified')).toBeVisible();
    await expect(researchRow.getByText('Rejected')).toBeVisible();

    await researchRow.getByRole('button', { name: 'Details' }).click();
    await expect(page.getByText('Faculty Remarks')).toBeVisible();
    await expect(page.getByText('Please attach signed certificate.', { exact: true })).toBeVisible();
    await page.getByRole('button', { name: 'Close', exact: true }).click();

    // Live ML AI Score page
    await page.goto('/student/ai-score');
    await expect(page.getByText('AI Assessment')).toBeVisible();
    await expect(page.getByText(/RandomForestRegressor model/i)).toBeVisible();
    await expect(page.getByText('[FALLBACK MODE]')).toHaveCount(0);
    await expect(page.getByText('Technical', { exact: true })).toBeVisible();
    const pageText = await page.locator('body').innerText();
    expect(pageText).not.toContain('NaN');
    expect(pageText).not.toContain('undefined');

    // PDF Report download
    await page.goto('/student/reports');
    const [download] = await Promise.all([
      page.waitForEvent('download'),
      page.getByRole('button', { name: 'Download Official Report' }).click(),
    ]);
    expect(download.suggestedFilename()).toBe('EduTrack_Report_profile.pdf');

    diag.assertClean();
  });

  test('4. Admin dashboard, users, activities, verifications, filtered reports, and settings', async ({ page }) => {
    const diag = attachDiagnostics(page);

    await loginViaUi(page, adminEmail);
    await expect(page).toHaveURL(/.*\/admin\/dashboard/);
    await expect(page.getByText('Platform Overview')).toBeVisible();

    await page.goto('/admin/students');
    await expect(page.getByText(studentName).first()).toBeVisible();

    await page.goto('/admin/activities');
    await expect(page.getByText(techTitle).first()).toBeVisible();

    await page.goto('/admin/verifications');
    await expect(page.getByText(techTitle).first()).toBeVisible();

    await page.goto('/admin/reports');
    const [naacDownload] = await Promise.all([
      page.waitForEvent('download'),
      page.getByRole('button', { name: 'Download Report' }).click(),
    ]);
    expect(naacDownload.suggestedFilename()).toBe('EduTrack_Admin_Report_naac.pdf');

    await page.getByText('Verification Summary').click();
    const [nbaDownload] = await Promise.all([
      page.waitForEvent('download'),
      page.getByRole('button', { name: 'Download Report' }).click(),
    ]);
    expect(nbaDownload.suggestedFilename()).toBe('EduTrack_Admin_Report_nba.pdf');

    await page.goto('/admin/settings');
    await expect(page.getByText('Platform Settings')).toBeVisible();
    await page.getByRole('button', { name: 'Save Settings' }).click();
    await expect(page.getByText('Settings saved successfully!')).toBeVisible();

    diag.assertClean();
  });

  test('5. Employer verified-only search, profile view, AI score, and strict zero-PII isolation', async ({ page }) => {
    const diag = attachDiagnostics(page);
    const employerApiPayloads = [];

    page.on('response', async (res) => {
      if (res.url().includes('/api/activities/employer/')) {
        employerApiPayloads.push(await res.text().catch(() => ''));
      }
    });

    await loginViaUi(page, employerEmail);
    await expect(page).toHaveURL(/.*\/employer\/verify-student/);

    await page.fill('input[placeholder="Enter a student name"]', studentName);
    await page.getByRole('button', { name: 'Search Records' }).click();

    await expect(page.getByText('Verified Institutional Profile')).toBeVisible();
    await expect(page.getByText('AI Growth Score')).toBeVisible();
    await page.getByRole('button', { name: 'View Full Profile' }).click();
    await expect(page.getByText(techTitle).first()).toBeVisible();

    const searchDom = await page.locator('body').innerText();
    expect(searchDom).not.toContain(researchTitle);
    expect(searchDom).not.toContain(studentEmail);

    await page.goto('/employer/verified-profiles');
    const profileRow = page.locator('tr', { hasText: studentName });
    await expect(profileRow).toBeVisible();
    await profileRow.getByRole('button', { name: 'View Details' }).click();

    await expect(page).toHaveURL(/.*\/employer\/students\/.+/);
    await expect(page.getByText(techTitle).first()).toBeVisible();

    const detailDom = await page.locator('body').innerText();
    expect(detailDom).not.toContain(researchTitle);
    expect(detailDom).not.toContain(studentEmail);

    const combinedPayloads = employerApiPayloads.join(' ');
    expect(combinedPayloads).not.toContain('studentId');
    expect(combinedPayloads).not.toContain(studentEmail);
    expect(combinedPayloads).not.toContain(researchTitle);

    diag.assertClean();
  });
});
