# WitchCraft Atelier

**Dibujás un sello a mano y se convierte en un hechizo.** Mod de Fabric para Minecraft 26.2.

[English](README.en.md) · [Cómo se hizo](docs/COMO_SE_HIZO.md) · [Créditos](NOTICE.md)

![Dibujar un sello de fuego en un atril y lanzarlo](docs/img/draw.gif)

Es un port de [Glyph Atelier](https://github.com/Tamara1001/GlyphAtelier), un juego que hicimos en Unity. Una red neuronal reconoce los trazos, un compilador arma el hechizo según qué signos hay y dónde están, y el resultado actúa sobre los bloques y las criaturas del mundo.

| | |
|---|---|
| ![Tornado de fuego arrancando bloques](docs/img/twister.gif) | ![Ola sobre el lago](docs/img/water.jpg) |
| ![Muro en ruinas rompiéndose](docs/img/earth.jpg) | ![El valle con la torre](docs/img/valley.jpg) |
| ![Grimorio](docs/img/grimoire.jpg) | ![Brushbuddy](docs/img/brushbuddy.jpg) |

## Qué tiene

- **Reconocimiento de dibujo.** 26 glifos (8 sigilos y 18 signos) con un modelo ONNX que corre en Java puro, sin librerías nativas.
- **Hechizos que se componen.** El sigilo elige el elemento. Los signos eligen la forma: chorro, abanico, lanza, orbe, muro, remolino. Su posición en el anillo cambia hacia dónde sale.
- **Física y destrucción.** El fuego prende, el viento empuja, la tierra levanta muros. Los bloques arrancados vuelan, chocan y vuelven a apoyarse.
- **Partículas en pixel art** que siguen la misma trayectoria que la física del servidor.
- **Lienzos** que flotan, se apoyan o van en un atril. Se giran, se inclinan y se dan vuelta. Hay puntas de distinto grosor, goma, deshacer y colores.
- **Grimorio** con 30 recetas y todos los glifos. Cualquier receta se puede calcar sobre el papel.
- **Brushbuddy**, un compañero que mira lo que dibujás, festeja, se asusta, vuela con el viento y se sacude el agua.
- **El valle del juego original**, construido por código. Un comando repara todo lo que se rompa.
- **Español e inglés.**

## Probarlo

1. Instalá [Fabric](https://fabricmc.net/use/installer/) para Minecraft 26.2 y [Fabric API](https://modrinth.com/mod/fabric-api). Poné el `.jar` del mod en la carpeta `mods`.
2. Creá un mundo **nuevo**, superplano, en creativo y con comandos.
3. Escribí `/atelier build`. En unos segundos aparece el valle y quedás dentro de la torre.
4. Agarrá lo que hay en los pedestales, hacé clic derecho y calcá el sello. Al cerrar el anillo se abre la puerta.
5. Afuera hay un desafío por elemento: encender el faro, llenar el aljibe, mover el molino, abrir la boca del gigante y despertar los cristales de la cueva. También hay un castillo para romper. `/atelier reset` deja todo como nuevo.

> `/atelier build` reemplaza el terreno en un radio de 92 bloques alrededor de 0, 0 y pone el mundo en pacífico. No lo uses en un mundo que quieras conservar.

| Control | Acción |
|---|---|
| `TAB` | Dibujar en el lienzo que mirás, o en el que tenés en la mano |
| `B` | Grimorio |
| Clic derecho y arrastrar | Girar el lienzo |
| `W` `A` `S` `D` | Inclinar el lienzo |
| `F` | Cambiar el lado por el que sale la magia |
| `/atelier cast <hechizo>` | Lanzar una receta sin dibujarla |
| `/atelier reset` | Reparar el mapa |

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
- **El mapa recuerda.** Cada bloque que cambia queda anotado con su estado original, sin importar qué lo rompió.

| Carpeta | Contenido |
|---|---|
| `src/main/.../core` | Reconocimiento, parser y compilador, en Java puro |
| `src/main/.../canvas`, `seal`, `net` | Lienzos, lectura de sellos y red |
| `src/main/.../spell`, `world` | Física de los hechizos, escombros, mapa y reparación |
| `src/main/.../mob`, `block` | Brushbuddy y atril |
| `src/client` | Vista de dibujo, grimorio, partículas y shader de la tinta |
| `tools/art.py` | Genera las texturas |

## Compilar

Hace falta Java 25.

```
./gradlew build
```

El `.jar` queda en `build/libs`. Los tests dibujan las 30 recetas y comprueban que cada una se lea bien.

## Créditos y licencia

Glyph Atelier es de Tamara D'Angelo y Alejo Warner. El modelo de reconocimiento y el diseño del parser vienen de wha-spell-simulator, de cosykid (Langkee Hong). El detalle está en [NOTICE.md](NOTICE.md).

Proyecto de fans no oficial, inspirado en *Witch Hat Atelier* de Kamome Shirahama. Licencia [GPL v3](LICENSE).
