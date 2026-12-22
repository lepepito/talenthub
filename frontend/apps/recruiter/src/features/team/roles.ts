import type { Role } from '../../api/types';

/** Le rôle « administrateur du service » est réservé à l'éditeur de TalentHub. */
export const ASSIGNABLE_ROLES: Role[] = ['COMPANY_ADMIN', 'RECRUITER', 'HIRING_MANAGER'];
