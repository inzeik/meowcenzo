package com.meowcenzo.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.math.PI
import kotlin.math.sin

private val Red = Color(0xFFC92A32)
private val Ink = Color(0xFF100E0E)
private val Cream = Color(0xFFE6D6B8)

// layer: 0 = sound ribbons, 1 = girl, 2 = her headphones, 3 = cat
private class Shape(val layer: Int, val color: Color, val d: String)

private val art = listOf(
    Shape(0, Ink, "M0 130 C200 0 450 0 640 60 C800 110 900 80 1000 20 L1000 100 C880 180 760 190 620 130 C420 60 200 100 0 260 Z"),
    Shape(0, Ink, "M1000 200 C880 280 860 400 920 500 C950 550 980 560 1000 565 L1000 470 C950 420 950 320 1000 290 Z"),
    Shape(1, Ink, "M0 1000 L0 620 C90 560 100 470 110 390 C130 200 270 90 450 90 C590 90 690 180 700 300 C640 250 590 240 560 245 C520 330 470 380 430 450 C390 560 430 650 500 700 C560 740 600 800 640 1000 Z"),
    Shape(1, Cream, "M560 245 C620 240 675 275 690 330 C695 355 690 375 696 390 C712 420 745 455 752 475 C756 492 735 495 715 497 C716 505 722 512 718 522 C716 530 708 532 704 535 C714 540 716 552 700 560 C706 575 708 600 685 615 C660 630 620 625 585 612 C570 650 570 700 590 760 C540 790 470 780 420 740 C450 700 455 650 440 600 C400 540 395 460 430 410 C480 370 530 320 560 245 Z"),
    Shape(1, Red, "M440 600 C480 650 540 660 585 612 C575 640 572 665 573 690 C525 690 470 660 440 600 Z"),
    Shape(1, Ink, "M585 385 C615 365 655 365 685 380 C650 378 620 380 585 385 Z"),
    Shape(1, Ink, "M600 420 C625 448 660 448 682 425 L694 440 L675 438 L678 455 L662 443 C640 455 615 445 600 420 Z"),
    Shape(1, Red, "M655 532 C675 525 695 530 706 536 C694 540 680 539 655 532 Z M655 534 C672 540 692 543 710 545 C700 565 670 565 655 534 Z"),
    Shape(1, Red, "M600 470 C625 460 655 470 660 495 C640 505 605 495 600 470 Z"),
    Shape(1, Ink, "M450 110 C560 130 640 220 700 300 C600 260 520 270 470 330 C440 370 400 400 390 470 C340 350 360 180 450 110 Z"),
    Shape(1, Red, "M430 130 C300 160 200 280 190 420 C180 560 130 640 60 700 C190 660 240 560 235 430 C235 300 310 190 430 130 Z"),
    Shape(1, Red, "M520 150 C600 180 650 230 675 270 C620 230 570 215 520 210 Z"),
    Shape(2, Cream, "M335 470 C290 260 340 130 470 100 C540 85 600 110 640 150 L615 175 C575 140 530 125 478 137 C375 160 340 280 385 465 Z"),
    Shape(2, Red, "M385 415 C445 415 490 470 490 535 C490 605 445 660 385 660 C325 660 280 605 280 535 C280 470 325 415 385 415 Z"),
    Shape(2, Ink, "M385 455 C425 455 455 490 455 535 C455 585 425 620 385 620 C345 620 315 585 315 535 C315 490 345 455 385 455 Z"),
    Shape(2, Cream, "M385 515 C397 515 405 524 405 536 C405 548 397 557 385 557 C373 557 365 548 365 536 C365 524 373 515 385 515 Z"),
    Shape(3, Ink, "M690 1000 C690 900 720 850 745 825 C715 790 710 750 720 715 L725 625 L780 670 C805 660 845 660 870 670 L925 625 L930 715 C945 750 935 795 905 825 C945 865 970 930 965 1000 Z"),
    Shape(3, Cream, "M720 715 L725 625 L780 670 L770 678 L737 648 L733 712 Z M930 715 L925 625 L870 670 L880 678 L913 648 L917 712 Z"),
    Shape(3, Red, "M735 670 L737 648 L765 675 Z M915 670 L913 648 L885 675 Z"),
    Shape(3, Cream, "M752 742 C765 760 790 760 803 742 C792 770 762 770 752 742 Z M847 742 C860 760 885 760 898 742 C887 770 857 770 847 742 Z"),
    Shape(3, Red, "M813 778 L837 778 L825 792 Z"),
    Shape(3, Cream, "M805 800 L720 790 L806 807 Z M805 812 L725 830 L808 818 Z M845 800 L930 790 L844 807 Z M845 812 L925 830 L842 818 Z"),
    Shape(3, Cream, "M705 750 C695 640 760 605 825 605 C890 605 955 640 945 750 L920 750 C925 665 875 632 825 632 C775 632 725 665 730 750 Z"),
    Shape(3, Cream, "M710 715 C730 715 742 735 742 757 C742 780 730 800 710 800 C690 800 678 780 678 757 C678 735 690 715 710 715 Z M940 715 C960 715 972 735 972 757 C972 780 960 800 940 800 C920 800 908 780 908 757 C908 735 920 715 940 715 Z"),
    Shape(3, Cream, "M855 920 C900 900 920 940 915 1000 L870 1000 C875 960 870 935 855 920 Z"),
    Shape(3, Red, "M710 735 C722 735 728 746 728 757 C728 770 720 780 710 780 C700 780 692 770 692 757 C692 746 698 735 710 735 Z M940 735 C952 735 958 746 958 757 C958 770 950 780 940 780 C930 780 922 770 922 757 C922 746 928 735 940 735 Z"),
)

/** Original three-tone poster: a girl and her cat listening to music, drawn on a 1000 x 1000 grid. */
@Composable
fun MeowPoster(modifier: Modifier = Modifier) {
    val paths = remember { art.map { it to PathParser().parsePathString(it.d).toPath() } }
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(Unit) { reveal.animateTo(1f, tween(1400, easing = FastOutSlowInEasing)) }
    val phase by rememberInfiniteTransition(label = "poster").animateFloat(
        0f, (2 * PI).toFloat(),
        infiniteRepeatable(tween(4000, easing = LinearEasing)),
        label = "phase"
    )

    Canvas(modifier.clipToBounds()) {
        drawRect(Red)
        val unit = maxOf(size.width, size.height) / 1000f
        translate((size.width - 1000f * unit) / 2f, 0f) {
            scale(unit, unit, pivot = androidx.compose.ui.geometry.Offset.Zero) {
                paths.forEach { (shape, path) ->
                    val hidden = 1f - reveal.value
                    val x = when (shape.layer) {
                        0 -> sin(phase) * 18f + hidden * 500f
                        else -> 0f
                    }
                    val y = when (shape.layer) {
                        1 -> hidden * 420f + sin(phase) * 4f
                        2 -> -hidden * 800f + sin(phase) * 4f + sin(phase * 4f) * 3f
                        3 -> hidden * 600f + sin(phase * 4f) * 6f
                        else -> 0f
                    }
                    translate(x, y) { drawPath(path, shape.color) }
                }
            }
        }
    }
}