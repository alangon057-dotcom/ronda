# Pruebas del push en el teléfono de Alan

Cada prueba se hace mandando un mensaje desde otra cuenta (la de Maia o una de
prueba) y mirando qué pasa en el teléfono de Alan. La app de prueba es
"Ronda prueba" (paquete `ar.alan.ronda.prueba`) y no toca la Ronda de todos.

1. **App cerrada del todo.** Sacar "Ronda prueba" de recientes, mandar un mensaje:
   el aviso tiene que llegar en segundos.
2. **Pantalla apagada, teléfono quieto 10 minutos.** Mandar un mensaje: tiene que
   llegar igual (es la prueba del modo ahorro de energía).
3. **Mientras graba un audio.** Abrir un chat, empezar a grabar y mandar un
   mensaje desde la otra cuenta: no tiene que sonar nada ni hablar la app
   (si no, se graba dentro del mensaje), y el mensaje tiene que aparecer después.
4. **Estado de los avisos.** En "Más → Estado de los avisos" tiene que decir a qué
   hora llegó el último aviso. Si dice "todavía no se registró", el teléfono no
   consiguió el identificador.
5. **Batería.** Repetir la prueba 1 con la optimización de batería activada y
   desactivada para Ronda, y anotar la diferencia.

Si algo falla, lo primero que hay que mirar es el estado de los avisos en la app:
ahí se ve si el push está configurado, si el teléfono se registró y cuándo llegó
el último aviso.
