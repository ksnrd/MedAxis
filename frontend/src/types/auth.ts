export type MedAxisRole = "Administrator" | "Doctor" | "Receptionist" | "Nurse";

export interface MedAxisUser {
  id: string;
  email: string;
  fullName: string;
  roles: MedAxisRole[];
}

export interface LoginResponse {
  accessToken: string;
  tokenType: string;
  expiresIn: number;
  user: MedAxisUser;
}