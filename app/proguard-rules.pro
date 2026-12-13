# Puntos de entrada: el sistema crea estas clases desde el manifiesto,
# asi que tienen que conservar el nombre exacto.
-keep class ar.alan.ronda.EntradaActivity { <init>(...); }
-keep class ar.alan.ronda.UsuariosActivity { <init>(...); }
-keep class ar.alan.ronda.ChatActivity { <init>(...); }
-keep class ar.alan.ronda.AdminActivity { <init>(...); }
-keep class ar.alan.ronda.MasActivity { <init>(...); }
-keep class ar.alan.ronda.BuscarActivity { <init>(...); }
-keep class ar.alan.ronda.GrupoActivity { <init>(...); }
-keep class ar.alan.ronda.CrearGrupoActivity { <init>(...); }
-keep class ar.alan.ronda.AcercaActivity { <init>(...); }
-keep class ar.alan.ronda.BorrarCuentaActivity { <init>(...); }
-keep class ar.alan.ronda.PersonasGruposActivity { <init>(...); }
-keep class ar.alan.ronda.AplicacionActivity { <init>(...); }
-keep class ar.alan.ronda.CuentaActivity { <init>(...); }
-keep class ar.alan.ronda.ChatOpcionesActivity { <init>(...); }
-keep class ar.alan.ronda.EstadoAvisosActivity { <init>(...); }
-keep class ar.alan.ronda.ReviveReceiver { <init>(...); }
-keep class ar.alan.ronda.ReengancheJobService { <init>(...); }
-keep class ar.alan.ronda.BloqueadosActivity { <init>(...); }
-keep class ar.alan.ronda.ProbarSonidosActivity { <init>(...); }
-keep class ar.alan.ronda.ChequeoReceiver { <init>(...); }
-keep class ar.alan.ronda.ArranqueReceiver { <init>(...); }
-keep class ar.alan.ronda.ApkProvider { <init>(...); }
-keep class ar.alan.ronda.AvisoService { <init>(...); }
-keep class ar.alan.ronda.RondaApp { <init>(...); }

# Solo renombrado. Se dejan apagados el recorte de codigo muerto y las
# optimizaciones porque esta version no se puede probar en un dispositivo:
# el renombrado es una transformacion predecible, las otras dos no.
-dontshrink
-dontoptimize

-dontwarn **

# Push (Firebase Cloud Messaging)
-keep class ar.alan.ronda.Push { *; }
-keep class ar.alan.ronda.AvisosPush { <init>(...); }
-keep class com.google.firebase.** { *; }
-keep class com.google.android.gms.** { *; }
