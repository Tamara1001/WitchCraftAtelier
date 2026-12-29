# WitchCraft Atelier

**Dibujás un sello a mano y se convierte en un hechizo.** Mod de Fabric para Minecraft 26.2.

[English](README.en.md) · [Cómo se hizo](docs/COMO_SE_HIZO.md) · [Créditos](NOTICE.md)

![Dibujar un sello de fuego con la pluma y lanzarlo](docs/img/draw.gif)

Es un port de [Glyph Atelier](https://github.com/Tamara1001/GlyphAtelier), un juego que hicimos en Unity. Una red neuronal reconoce los trazos, un compilador arma el hechizo según qué signos hay y dónde están, y el resultado actúa sobre los bloques y las criaturas del mundo.

| | |
|---|---|
| ![Tornado de fuego arrancando bloques del castillo](docs/img/twister.gif) | ![Chorro de agua llenando el aljibe](docs/img/water.gif) |
| ![Casa del castillo rompiéndose en pedazos](docs/img/earth.jpg) | ![El valle visto desde el castillo](docs/img/valley.jpg) |
| ![Cueva de los cristales](docs/img/cave.jpg) | ![La torre](docs/img/tower.jpg) |
| ![Sello de fuego activo en una página del cuaderno](docs/img/notebook.jpg) | ![Tornado de fuego con shaders](docs/img/shaders.jpg) |
| ![Aprendiz con sombrero y túnica, junto a varios Brushbuddy](docs/img/outfit.jpg) | ![Grimorio](docs/img/grimoire.jpg) |

## Qué tiene

- **Reconocimiento de dibujo.** 26 glifos (8 sigilos y 18 signos) con un modelo ONNX que corre en Java puro, sin librerías nativas.
- **Hechizos que se componen.** El sigilo elige el elemento. Los signos eligen la forma: chorro, abanico, lanza, orbe, muro, remolino. Su posición en el anillo cambia hacia dónde sale.
- **Agua por volúmenes.** El chorro cae en arco y deja agua de verdad: corre, se nivela, llena pozos, desborda, arrastra y apaga el fuego. Después se seca.
- **Fuego con reglas propias.** Prende y salta un par de veces, pero se apaga solo antes de llevarse el valle.
- **Física y destrucción.** El viento empuja y la tierra levanta muros. Los bloques arrancados vuelan, chocan y vuelven a apoyarse.
- **Partículas en pixel art** que siguen la misma trayectoria que la física del servidor.
- **Plumas y lienzos.** Cinco plumas en 3D y cuatro lienzos: hoja, hoja grande, cartel y un cuaderno de ocho páginas con pestañas. El lienzo se queda en la mano, o se deja flotando, apoyado o en un atril.
- **Grimorio** con 30 recetas y todos los glifos. Cualquier receta se puede calcar sobre el papel.
- **Brushbuddy**, un compañero que mira lo que dibujás, festeja, se asusta, vuela con el viento y se sacude el agua.
- **Traje de aprendiz**: sombrero y túnica que se ponen sobre cualquier skin.
- **Un valle construido por código**, con una torre para aprender, cinco desafíos y un castillo para romper. Un comando repara todo.
- **Español e inglés.**

## Probarlo

1. Instalá [Fabric](https://fabricmc.net/use/installer/) para Minecraft 26.2 y [Fabric API](https://modrinth.com/mod/fabric-api). Poné el `.jar` del mod en la carpeta `mods`.
2. Creá un mundo **nuevo**, superplano, en creativo y con comandos.
3. Escribí `/atelier build`. En unos segundos aparece el valle y quedás dentro de la torre.
4. Agarrá la pluma y el lienzo de los pedestales, uno en cada mano. Hacé clic derecho y calcá el sello. Al cerrar el anillo se abre la puerta.
5. Afuera hay un desafío por elemento: encender el faro, llenar el aljibe, mover el molino, abrir la boca del gigante y despertar los cristales de la cueva. También hay un castillo para romper y lienzos en blanco para inventar. `/atelier reset` deja todo como nuevo.
6. Con `/atelier kit` recibís dos plumas y tres lienzos. El resto está en los cofres y barriles del valle.

> `/atelier build` reemplaza el terreno en un radio de 92 bloques alrededor de 0, 0, pone el mundo en pacífico y apaga la aparición de criaturas. No lo uses en un mundo que quieras conservar.

Para dibujar hace falta una pluma en una mano. El lienzo va en la otra, en un atril o flotando.

| Control | Acción |
|---|---|
| Clic derecho o `TAB` | Dibujar en el lienzo de la mano, o en el que mirás |
| `E` apretada un segundo | Dejar flotando el lienzo de la mano |
| Agachado y clic derecho | Lanzar lo que ya está dibujado, o apoyar el lienzo en un bloque |
| `B` | Grimorio |
| `/atelier kit` | Recibir dos plumas, tres lienzos y el traje |
| `/atelier cast <hechizo>` | Lanzar una receta sin dibujarla |
| `/atelier reset` | Reparar el mapa |

Mientras dibujás:

| Control | Acción |
|---|---|
| `1` a `5` | Cambiar de pluma. En el cuaderno, con `Mayús` |
| `1` a `8` | En el cuaderno, abrir esa página. También con un clic en la pestaña |
| `E`, `Z`, `Supr` | Goma, deshacer, limpiar la hoja |
| `F` | Dar vuelta el lienzo: el hechizo sale por el otro lado |
| `R` | Lanzar de nuevo |
| Clic derecho y arrastrar | Girar el lienzo |
| `W` `A` `S` `D` | Inclinar el lienzo |
| Rueda | Acercar o alejar |

Funciona con Sodium e Iris. Probado con el shaderpack Complementary Reimagined.

## Cómo funciona

```mermaid
flowchart LR
    A[Trazos del mouse] -->|tinta| B[Servidor]
    B --> C[Red neuronal<br/>qué glifo es]
    C --> D[Parser<br/>anillo, sigilo, signos]
    D --> E[Compilador<br/>elemento y forma]
    E --> F[Física en bloques<br/>y entidades]
    E -->|hechizo + semilla| G[Partículas<br/>en cada cliente]
```

- **El servidor decide.** El cliente manda la tinta y nunca dice qué dibujó. La lectura corre en otro hilo para no frenar el juego.
- **Una sola cuenta para física y efectos.** Los clientes reciben el hechizo y una semilla, y calculan la misma trayectoria que el servidor.
- **El núcleo no depende de Minecraft.** Por eso se prueba sin abrir el juego.
- **El agua no conoce Minecraft.** Es una grilla aparte: el servidor la calcula y manda solo las celdas que cambian.
- **El mapa recuerda.** Cada bloque que cambia queda anotado con su estado original, sin importar qué lo rompió.

| Carpeta | Contenido |
|---|---|
| `src/main/.../core` | Reconocimiento, parser y compilador, en Java puro |
| `src/main/.../canvas`, `seal`, `net` | Lienzos, lectura de sellos y red |
| `src/main/.../spell`, `water` | Física de los hechizos y agua por volúmenes |
| `src/main/.../world`, `challenge` | Escombros, fuego, mapa, reparación y desafíos |
| `src/main/.../mob`, `outfit`, `block` | Brushbuddy, traje y atril |
| `src/client` | Vista de dibujo, grimorio, partículas, agua y brillo de la tinta |
| `tools/art*.py` | Generan las texturas y las plumas |

## Compilar

Hace falta Java 25.

```
./gradlew build
```

El `.jar` queda en `build/libs`. Los tests dibujan las 30 recetas y comprueban que cada una se lea bien, y que el agua no aparezca ni se pierda.

## Créditos y licencia

Glyph Atelier es de Tamara D'Angelo y Alejo Warner. El modelo de reconocimiento y el diseño del parser vienen de wha-spell-simulator, de cosykid (Langkee Hong). El detalle está en [NOTICE.md](NOTICE.md).

Proyecto de fans no oficial, inspirado en *Witch Hat Atelier* de Kamome Shirahama. Licencia [GPL v3](LICENSE).
