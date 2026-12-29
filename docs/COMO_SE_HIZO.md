# Cómo se hizo

La mayor parte del código la escribió un agente de IA. Yo definí el proyecto y su alcance, y puse la base: el juego original en Unity, con sus reglas, sus textos y su mapa.

## El reparto

| Decidí yo | Hizo la IA |
|---|---|
| Portar Glyph Atelier y a qué versión | Pasar el núcleo de C# a Java |
| Qué entra en la demo y qué queda afuera | Escribir la red, la física, las partículas y la interfaz |
| Que lo principal sean las partículas y la física | Programar el generador del valle, que partió del mapa de Unity |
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
- **El agua de Minecraft no servía.** O inundaba el mapa o quedaba en charcos quietos. Ahora los hechizos usan agua propia: cada celda guarda un volumen que cae, corre y se nivela, y un test controla que no se cree ni se pierda.
- **Los escombros flotando saturaban la red.** El servidor avisaba cada movimiento. Ahora avisa cada tanto, y el agua quieta no se vuelve a mandar.
- **El fuego se comía el valle.** El de los hechizos tiene sus propias reglas: salta pocas veces y se apaga solo.
- **Iris no conocía las partículas.** El mod le avisa qué tipo de dibujo son.
- **La tinta se apagaba con shaders.** Los shaderpacks reemplazan el programa que la hacía brillar. Si hay uno activo, la tinta usa un tipo de dibujo que ellos sí tratan como luz.

## Qué falta

- Corregir a mano el arte base.
- Probarlo en un servidor con varias personas.
- Darles un efecto propio a los signos menos usados. Todos se reconocen, pero algunos todavía comparten forma.
