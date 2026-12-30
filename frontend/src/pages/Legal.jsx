import { useEffect } from "react";
import { Link, NavLink } from "react-router-dom";
import { ArrowLeft, Cookie, FileText, Scale, ShieldCheck } from "lucide-react";
import { CONTACT_EMAIL, LEGAL_OWNER, LEGAL_PAGES } from "../config/legal";
import { hasSession, useAuth } from "../context/auth";
import { AnalyticsPreferences } from "../components/AnalyticsPreferences";
import PublicFooter from "../components/PublicFooter";
import { Button } from "../components/ui/button";
import { Surface } from "../components/ui/surface";
import "./Legal.css";

function Contact() {
  return <a href={`mailto:${CONTACT_EMAIL}`}>{CONTACT_EMAIL}</a>;
}

function Notice() {
  return (
    <>
      <h2>Titular y contacto</h2>
      <p><strong>{LEGAL_OWNER}</strong> es el titular de Fuelytics, disponible en <a href="https://fuelytics.davidcambra.com/">fuelytics.davidcambra.com</a>. Es un proyecto personal, gratuito y actualmente sin monetización.</p>
      <p><Contact /></p>
      <h2>Finalidad del sitio</h2>
      <p>Fuelytics te permite organizar el historial de tus vehículos, calcular consumos y gastos, consultar precios de carburantes y compartir los datos que tú elijas. Las <Link to={LEGAL_PAGES.terms.path}>condiciones de uso</Link> explican el alcance de estas funciones.</p>
      <h2>Código y contenidos</h2>
      <p>El código de Fuelytics se distribuye bajo la licencia MIT. Puedes consultar el texto de la licencia en el <a href="https://github.com/DavidCambra18/fuelytics">repositorio del proyecto</a>. Conservas los derechos sobre los contenidos que aportas. Las marcas, los mapas y las fuentes de datos de terceros se rigen por sus propias condiciones.</p>
      <h2>Fuentes externas</h2>
      <p>Los precios proceden del servicio público español de precios de carburantes. La cartografía es de <a href="https://www.openstreetmap.org/copyright">OpenStreetMap y sus colaboradores</a>. Al seguir un enlace externo, como las indicaciones de Google Maps, accedes al servicio de su titular.</p>
    </>
  );
}

function Privacy() {
  return (
    <>
      <h2>Quién trata tus datos</h2>
      <p>El responsable del tratamiento es <strong>{LEGAL_OWNER}</strong>, titular de Fuelytics. Puedes escribirle a <Contact />.</p>
      <h2>Qué información se utiliza y para qué</h2>
      <ul>
        <li><strong>Cuenta.</strong> Al escribir el correo y el nombre de usuario se consulta su disponibilidad. Para crear la cuenta hacen falta ambos y un método de acceso. Si eliges contraseña, se guarda una huella calculada con bcrypt. El nombre y los apellidos son opcionales en el registro por correo.</li>
        <li><strong>Acceso con Google.</strong> Si lo eliges, Google facilita un identificador y tu correo verificado. Al crear la cuenta también se pueden guardar tu nombre y apellidos si Google los proporciona.</li>
        <li><strong>Garaje.</strong> Con los datos que introduces, como matrícula, kilometraje, repostajes, tiempo de conducción, notas, gastos y neumáticos, se generan tu historial, estadísticas y recordatorios.</li>
        <li><strong>Comunidad.</strong> Se gestionan las solicitudes de amistad, insignias, clasificaciones y notificaciones. Si el envío de correo está activo, puedes recibir mensajes de bienvenida y solicitudes de amistad.</li>
        <li><strong>Seguridad.</strong> Se utilizan identificadores de sesión, fechas de actividad y datos técnicos como la dirección IP para autenticar accesos, limitar intentos y prevenir abusos.</li>
      </ul>
      <h2>Qué pueden ver otras personas</h2>
      <p>Tu perfil comienza como privado. Tu nombre de usuario puede identificarte ante otros usuarios en las funciones sociales. En <strong>Ajustes → Privacidad</strong> decides si publicas el perfil y, por separado, cada vehículo. Un vehículo público puede aparecer en las clasificaciones. Puedes controlar si compartes también sus repostajes, gastos y estadísticas.</p>
      <p>Los datos públicos pueden consultarse desde fuera de tu cuenta. Si vuelves a hacerlos privados, otras personas podrían conservar copias obtenidas antes del cambio.</p>
      <h2>Mapa y ubicación</h2>
      <p>Al registrar un repostaje o una recarga puedes guardar el establecimiento en tu historial privado. Si pulsas «Cerca de mí» y das permiso, enviamos tu posición al servidor para buscar gasolineras cercanas. Las coordenadas de la búsqueda no se guardan en el repostaje. Puedes compartir la marca por vehículo en Privacidad. La dirección y el nombre escrito a mano permanecen privados.</p>
      <p>Puedes explorar el mapa sin dar acceso a tu ubicación. Si pulsas el botón de ubicación y das permiso, el navegador centra el mapa y calcula distancias. Al buscar, Fuelytics recibe las coordenadas del centro del mapa, el radio y el combustible elegido. Ese centro puede coincidir con tu posición.</p>
      <p>Al mostrar el mapa, el navegador solicita a OpenStreetMap imágenes de la zona visible y comunica tu dirección IP. Si abres una ruta en Google Maps se envía el destino seleccionado.</p>
      <h2>En qué se basa el tratamiento</h2>
      <p>Las comprobaciones de alta y las funciones que solicitas se basan en las medidas previas al registro y en la ejecución de las condiciones de uso. La protección de cuentas y la prevención de abusos responden al interés legítimo de mantener el servicio seguro.</p>
      <p>El uso de tu ubicación y la analítica opcional dependen de tu consentimiento. Puedes retirarlo desde los permisos del navegador y la <Link to={LEGAL_PAGES.cookies.path}>política de cookies</Link>, respectivamente. Retirarlo no afecta al uso anterior. Fuelytics no toma decisiones automatizadas con efectos jurídicos o similares sobre ti.</p>
      <h2>Proveedores y transferencias</h2>
      <p>Los proveedores de alojamiento, base de datos y correo pueden tratar los datos necesarios para prestar sus servicios. Según las funciones que utilices, intervienen <a href="https://policies.google.com/privacy?hl=es">Google</a>, <a href="https://osmfoundation.org/wiki/Privacy_Policy">OpenStreetMap</a> y, si aceptas la analítica, <a href="https://vercel.com/docs/analytics/privacy-policy">Vercel Web Analytics</a>.</p>
      <p>Estos proveedores pueden tratar información fuera del Espacio Económico Europeo. Sus políticas enlazadas explican dónde operan y las garantías que ofrecen. Fuelytics no vende tus datos ni los utiliza para publicidad personalizada.</p>
      <h2>Cuánto tiempo se conservan</h2>
      <p>La información de tu cuenta y del garaje se conserva mientras mantengas la cuenta o hasta que borres los registros. Al eliminar la cuenta se borran sus datos asociados de la base activa y se invalidan sus sesiones. Las copias de seguridad pueden conservar datos residuales hasta su rotación.</p>
      <p>La limpieza diaria elimina los avisos leídos que superen 90 días desde su creación y los no leídos que superen 180 días. Los avisos de mantenimiento pendientes tienen un ciclo propio. Las confirmaciones temporales de Google caducan en 5 minutos para acceder y 10 para completar el registro.</p>
      <h2>Tus derechos</h2>
      <p>Puedes solicitar acceso, rectificación, supresión, limitación, oposición y portabilidad de tus datos cuando corresponda. En Ajustes puedes editar tu perfil y, en el apartado Cuenta, eliminarlo. Para otras solicitudes puedes escribir a <Contact />.</p>
      <p>También puedes presentar una reclamación ante la <a href="https://www.aepd.es/">Agencia Española de Protección de Datos</a> o ante la autoridad de control que te corresponda.</p>
    </>
  );
}

function Cookies() {
  return (
    <>
      <AnalyticsPreferences />
      <h2>Acceso a tu cuenta</h2>
      <p>Cuando inicias sesión, Fuelytics guarda una cookie técnica llamada <code>__Host-fuelytics</code> (<code>fuelytics-local</code> en desarrollo local). Contiene un identificador aleatorio que el navegador envía a la API. El código de la página no puede leerlo.</p>
      <p>Por defecto es una cookie de sesión. El navegador suele eliminarla al cerrarse, aunque puede recuperarla si restaura la sesión. Si marcas <strong>Mantener mi sesión iniciada</strong>, se conserva hasta 30 días. En ambos casos el servidor limita la sesión a 30 días y la invalida tras 14 días sin actividad.</p>
      <p>En un equipo compartido, cierra sesión al terminar. Así se revoca el acceso y se borra la cookie de ese navegador. Bloquear las cookies de sesión impide mantener el acceso a tu cuenta.</p>
      <h2>Preferencias del navegador</h2>
      <p>Fuelytics utiliza el almacenamiento local de tu dispositivo para recordar tus preferencias entre visitas.</p>
      <ul>
        <li><code>fuelytics:sidebar-mode</code> recuerda el estado del menú lateral.</li>
        <li><code>fuelytics:welcome-tour:v1:…</code> guarda el estado de la guía de bienvenida para cada nombre de usuario.</li>
        <li><code>fuelytics:session-change</code> avisa a las otras pestañas de que deben volver a comprobar la sesión. No permite iniciar sesión.</li>
        <li><code>fuelytics:analytics:v1</code> recuerda durante 180 días si aceptas o rechazas la analítica. Al vencer el plazo, se vuelve a pedir tu elección.</li>
      </ul>
      <p>Los valores permanecen hasta que se sustituyen o borras los datos del sitio en tu navegador. Si borras las preferencias, la analítica volverá a estar desactivada.</p>
      <h2>Analítica de visitas</h2>
      <p>Solo si aceptas, se activa Vercel Web Analytics para medir visitas a Inicio y Gasolineras. Se excluyen los parámetros de la dirección, los perfiles y las páginas de tu cuenta. Vercel utiliza datos técnicos de la conexión para distinguir visitas sin cookies de terceros y descarta el identificador de visita en 24 horas. Consulta la <a href="https://vercel.com/docs/analytics/privacy-policy">información de Vercel</a>.</p>
      <p>Puedes rechazar la analítica en cualquier momento con el control de esta página. El resto de funciones seguirá disponible.</p>
      <h2>Otros servicios</h2>
      <p>Si solicitas el acceso con Google, se carga su componente de identificación, que puede utilizar sus propias cookies. El mapa de gasolineras solicita imágenes a OpenStreetMap. Consulta la <Link to={LEGAL_PAGES.privacy.path}>política de privacidad</Link> para saber qué datos reciben.</p>
    </>
  );
}

function Terms() {
  return (
    <>
      <h2>Qué ofrece Fuelytics</h2>
      <p>Fuelytics es un proyecto personal de acceso gratuito. Puedes consultar las gasolineras sin registrarte. Al crear una cuenta aceptas estas condiciones para guardar tu historial, gestionar vehículos y participar en la comunidad.</p>
      <h2>Tu cuenta</h2>
      <p>Utiliza un correo al que tengas acceso, protege tus credenciales y cierra sesión en dispositivos compartidos. Si detectas un acceso ajeno, escribe a <Contact />.</p>
      <h2>Uso responsable</h2>
      <p>Registra únicamente información que tengas derecho a utilizar. Evita incluir datos personales de otras personas en las notas o campos que compartas. No está permitido suplantar identidades, acosar, enviar mensajes abusivos, acceder a cuentas ajenas ni interferir con el funcionamiento del servicio.</p>
      <p>Conservas tus derechos sobre tus contenidos. Autorizas a Fuelytics a almacenarlos, procesarlos y mostrarlos para prestar las funciones que elijas, respetando tus ajustes de visibilidad.</p>
      <h2>Precios, cálculos y recordatorios</h2>
      <p>Las estimaciones dependen de tus registros y de la actualización de las fuentes externas. Comprueba los precios en la estación y contrasta los plazos de mantenimiento con las indicaciones del fabricante o de tu taller. Utiliza la aplicación con el vehículo detenido en un lugar seguro.</p>
      <h2>Disponibilidad y cambios</h2>
      <p>El servicio puede interrumpirse por mantenimiento o incidencias. Guarda una copia de la información que necesites conservar. El titular podrá limitar el acceso ante abusos para proteger el servicio y a sus usuarios. Estas condiciones no limitan los derechos que te reconozca la ley.</p>
      <p>Las actualizaciones de estas condiciones se publicarán aquí con su fecha de revisión. Puedes dejar de utilizar Fuelytics y eliminar tu cuenta en <strong>Ajustes → Cuenta</strong>. La <Link to={LEGAL_PAGES.privacy.path}>política de privacidad</Link> explica qué ocurre con tus datos.</p>
    </>
  );
}

const documents = { notice: Notice, privacy: Privacy, cookies: Cookies, terms: Terms };
const icons = { notice: Scale, privacy: ShieldCheck, cookies: Cookie, terms: FileText };

export default function Legal({ id }) {
  const { session } = useAuth();
  const loggedIn = hasSession(session);
  const { title } = LEGAL_PAGES[id];
  const Document = documents[id];
  useEffect(() => {
    const previous = document.title;
    document.title = `${title} · Fuelytics`;
    return () => { document.title = previous; };
  }, [title]);

  return (
    <div className="fl-public-shell">
      <header className="section-shell fl-public-header">
        <Link to="/" className="fl-wordmark" aria-label="Fuelytics · Inicio">Fuelytics<span aria-hidden="true">.</span></Link>
        <Button asChild variant="ghost">
          <Link to={loggedIn ? "/settings?tab=legal" : "/"}><ArrowLeft aria-hidden="true" />{loggedIn ? "Ajustes" : "Inicio"}</Link>
        </Button>
      </header>
      <main className="section-shell fl-legal-layout">
        <nav aria-label="Documentos legales" className="fl-legal-nav">
          {Object.entries(LEGAL_PAGES).map(([key, page]) => {
            const Icon = icons[key];
            return <NavLink key={key} to={page.path}><Icon aria-hidden="true" />{page.title}</NavLink>;
          })}
        </nav>
        <Surface as="article" className="fl-legal-article">
          <header>
            <h1 className="fl-page-title">{title}</h1>
            <p className="mt-2 text-sm">Última actualización el <time dateTime="2026-12-29">29 de diciembre de 2026</time></p>
          </header>
          <Document />
        </Surface>
      </main>
      <PublicFooter />
    </div>
  );
}
