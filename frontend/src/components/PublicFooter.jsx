import ProjectLinks from "./ProjectLinks";
import { NavLink } from "react-router-dom";
import { LEGAL_PAGES } from "../config/legal";

export default function PublicFooter() {
  return (
    <footer className="fl-site-footer mt-auto shrink-0 border-t border-white/[0.06]">
      <div className="section-shell fl-footer-inner">
        <p className="text-xs text-slate-400">© {new Date().getFullYear()} Fuelytics</p>
        <nav aria-label="Información legal" className="fl-footer-legal">
          {Object.values(LEGAL_PAGES).map(({ path, title }) => <NavLink key={path} to={path}>{title}</NavLink>)}
        </nav>
        <nav aria-label="Enlaces del proyecto" className="flex flex-wrap items-center justify-center gap-x-3">
          <ProjectLinks footer />
        </nav>
      </div>
    </footer>
  );
}
