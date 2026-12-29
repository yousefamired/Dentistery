import { MatDialog } from '@angular/material/dialog';
import { FormDialog } from '../../shared/form.dialog';
import { today } from '../../core/util/dates';
import { Patient, PatientsApi } from './patients.api';

export const alertLines = (text: string) => text.split('\n').map((line) => line.trim()).filter(Boolean);

const PHONE = /^\+?[0-9 ]{7,20}$/;

/** Add a patient, or edit one. `typed` is what was already typed in a search box: a name or a phone number. */
export function openPatientForm(dialog: MatDialog, api: PatientsApi, patient: Patient | null, then: (saved: Patient) => void, typed = ''): void {
  const typedPhone = PHONE.test(typed.trim());
  FormDialog.open<Patient>(dialog, {
    title: patient ? 'patients.edit' : 'patients.add',
    fields: [
      { name: 'fullName', label: 'patients.fullName', required: true, maxLength: 120, value: patient?.fullName ?? (typedPhone ? '' : typed) },
      { name: 'phone', label: 'patients.phone', type: 'tel', required: true, pattern: PHONE, wrong: 'validation.phone', value: patient?.phone ?? (typedPhone ? typed : '') },
      { name: 'birthDate', label: 'patients.birthDate', type: 'date', min: '1900-01-01', max: today(), value: patient?.birthDate ?? '' },
      ...(patient ? [] : [{ name: 'alerts', label: 'patients.alerts', type: 'textarea' as const, maxLength: 1000, hint: 'patients.alertsHint' }]),
      { name: 'notes', label: 'patients.notes', type: 'textarea', maxLength: 2000, value: patient?.notes ?? '' },
    ],
    save: (v) => {
      const request = {
        fullName: v['fullName'] as string, phone: v['phone'] as string, birthDate: (v['birthDate'] as string) || null, notes: v['notes'] as string,
      };
      return patient ? api.update(patient.id, request) : api.add({ ...request, alerts: alertLines(v['alerts'] as string) });
    },
  }, then);
}

export function openAlertsForm(dialog: MatDialog, api: PatientsApi, patient: Patient, then: (saved: Patient) => void): void {
  FormDialog.open<Patient>(dialog, {
    title: 'patients.editAlerts',
    fields: [{
      name: 'alerts', label: 'patients.alerts', type: 'textarea', maxLength: 1000, hint: 'patients.alertsHint', value: patient.alerts.join('\n'),
    }],
    save: (v) => api.changeAlerts(patient.id, alertLines(v['alerts'] as string)),
  }, then);
}
