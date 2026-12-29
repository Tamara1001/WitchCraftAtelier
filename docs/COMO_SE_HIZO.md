# Cómo se hizo

La mayor parte del código la escribió un agente de IA. Yo definí el proyecto y su alcance, y puse la base: el juego original en Unity, con sus reglas, sus textos y su mapa.

## El reparto

| Decidí yo | Hizo la IA |
|---|---|
| Portar Glyph Atelier y a qué versión | Pasar el núcleo de C# a Java |
| Qué entra en la demo y qué queda afuera | Escribir la red, la física, las partículas y la interfaz |
| Que lo principal sean las partículas y la física | Programar el generador del valle a partir del mapa de Unity |
| Que el mapa se pueda romper entero y reparar | Generar una primera base de texturas |

## El método

1. **Acotar primero.** Antes de escribir código se cerró una lista: qué glifos, qué zonas del mapa, qué efectos.
2. **Portar lo que ya funcionaba.** El reconocimiento se pasó sin tocar Minecraft y se verificó con tests.
3. **Probar dentro del juego.** En cada etapa el agente compila, abre Minecraft, lanza hechizos, dibuja con el mouse y mira las capturas.
4. **Corregir por lo que se ve.** Buena parte de los arreglos salió de una captura, no de un error.

## Problemas que aparecieron

- **Una receta se leía mal.** Tres signos muy juntos se fusionaban en uno. Lo detectó el test que dibuja las 30 recetas.
- **La magia se iba al cielo.** Un solo signo inclinaba tanto el hechizo que pasaba por encima de todo. Se suavizó la puntería.
- **Las patas del atril tapaban el papel.** El modelo estaba inclinado para el lado equivocado.
- **Los charcos inundaban el mapa.** Ahora el agua de los hechizos usa el nivel que no se expande.
- **Iris no conocía las partículas.** El mod le avisa qué tipo de dibujo son.

## Qué falta

- Corregir a mano el arte base.
- Probarlo en un servidor con varias personas.
- Darles un efecto propio a los signos menos usados. Todos se reconocen, pero algunos todavía comparten forma.
