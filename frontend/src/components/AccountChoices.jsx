import { Link } from "react-router-dom";
import { LEGAL_OWNER, LEGAL_PAGES } from "../config/legal";

function PolicyLink({ page, children }) {
  return <Link to={LEGAL_PAGES[page].path} target="_blank" rel="noopener noreferrer" className="fl-policy-link">
    {children}<span className="sr-only"> (se abre en otra pestaña)</span>
  </Link>;
}

export function PrivacyNotice() {
  return (
    <p className="text-sm leading-5 text-[var(--muted-foreground)]">
      {LEGAL_OWNER} usa tus datos para comprobar la disponibilidad, gestionar tu cuenta y proteger el acceso.
      Consulta cómo acceder, corregir o eliminar tus datos en la <PolicyLink page="privacy">política de privacidad</PolicyLink>.
    </p>
  );
}

export function TermsAcceptance({ accepted, onChange, disabled }) {
  return (
    <label className="fl-account-choice">
      <input type="checkbox" name="termsAccepted" required disabled={disabled} checked={accepted} onChange={(event) => onChange(event.target.checked)} />
      <span>Acepto las <PolicyLink page="terms">condiciones de uso</PolicyLink> y he leído la <PolicyLink page="privacy">política de privacidad</PolicyLink>.</span>
    </label>
  );
}

export function RememberSession({ remember, onChange, disabled }) {
  return (
    <label className="fl-account-choice">
      <input type="checkbox" name="remember" disabled={disabled} checked={remember} onChange={(event) => onChange(event.target.checked)} />
      <span>Mantener mi sesión iniciada</span>
    </label>
  );
}
