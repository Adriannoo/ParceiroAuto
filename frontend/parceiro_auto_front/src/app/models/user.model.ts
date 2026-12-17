export interface User {
  id: number;
  login: string;
  name: string | null;
}

export interface UserRegistration {
  name: string;
  email: string;
  password: string;
}

/** Resposta do cadastro: a conta espera o código enviado por e-mail. */
export interface VerificationPending {
  login: string;
  codeValidMinutes: number;
}

export interface AuthResponse {
  token: string;
  user: User;
}