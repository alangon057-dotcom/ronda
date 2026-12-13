package ar.alan.ronda;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;

/**
 * La revisión de mensajes nuevos: privados y grupos.
 * La usan el chequeo de fondo y el servicio que avisa al instante.
 */
public class Chequeo {

    /** Devuelve true si pudo revisar (aunque no hubiera mensajes nuevos). */
    public static boolean revisar(Context contexto) {
        if (!Api.hayServidorConfigurado() || !Sesion.hay(contexto)) {
            return false;
        }
        String token = Sesion.token(contexto);
        long yo = Sesion.id(contexto);
        List<Mensaje> deOtros = new ArrayList<Mensaje>();

        List<Api.Usuario> usuarios;
        try {
            usuarios = Api.usuarios(token);
        } catch (Exception e) {
            falla(contexto, e);
            return false;
        }
        for (int i = 0; i < usuarios.size(); i++) {
            Api.Usuario u = usuarios.get(i);
            if (u.yo) {
                continue;
            }
            try {
                List<Mensaje> nuevos = Api.mensajes(token, u.id,
                        Almacen.ultimoId(contexto, String.valueOf(u.id)), Config.LIMITE_MENSAJES);
                juntar(contexto, String.valueOf(u.id), nuevos, yo, deOtros);
            } catch (Exception e) {
                falla(contexto, e);
                return false;
            }
        }

        List<Api.Grupo> grupos;
        try {
            grupos = Api.grupos(token);
        } catch (Exception e) {
            falla(contexto, e);
            return false;
        }
        for (int i = 0; i < grupos.size(); i++) {
            Api.Grupo g = grupos.get(i);
            String clave = "g" + g.id;
            try {
                List<Mensaje> nuevos = Api.mensajesGrupo(token, g.id,
                        Almacen.ultimoId(contexto, clave), Config.LIMITE_MENSAJES);
                for (int j = 0; j < nuevos.size(); j++) {
                    nuevos.get(j).grupoNombre = g.nombre;
                }
                juntar(contexto, clave, nuevos, yo, deOtros);
            } catch (Exception e) {
                falla(contexto, e);
                return false;
            }
        }

        Almacen.guardarUltimoChequeo(contexto, System.currentTimeMillis());
        Almacen.limpiarFallaChequeo(contexto);
        Notificador.cancelarFalla(contexto);
        if (!deOtros.isEmpty()) {
            Notificador.notificarMensajes(contexto, deOtros, yo);
        }
        return true;
    }

    /** Guarda lo nuevo de una conversación y junta los mensajes de otros para el aviso. */
    private static void juntar(Context contexto, String clave, List<Mensaje> nuevos, long yo,
                               List<Mensaje> deOtros) {
        if (nuevos == null || nuevos.isEmpty()) {
            return;
        }
        long maximo = Almacen.ultimoId(contexto, clave);
        for (int j = 0; j < nuevos.size(); j++) {
            Mensaje m = nuevos.get(j);
            if (m.id > maximo) {
                maximo = m.id;
            }
            if (!m.esMio(yo)) {
                deOtros.add(m);
            }
        }
        Almacen.agregar(contexto, clave, nuevos);
        Almacen.guardarUltimoId(contexto, clave, maximo);
    }

    private static void falla(Context contexto, Exception e) {
        String corto = Api.corto(e);
        if (e instanceof Api.Error && ((Api.Error) e).sinSesion()) {
            Sesion.borrar(contexto);
            corto = "La sesión venció. Hay que volver a entrar con el nombre y la clave.";
        }
        Almacen.anotarFallaChequeo(contexto, corto);
        if (Almacen.vecesFallaChequeo(contexto) >= Config.FALLAS_PARA_AVISAR) {
            Notificador.notificarFalla(contexto, corto);
        }
    }
}
