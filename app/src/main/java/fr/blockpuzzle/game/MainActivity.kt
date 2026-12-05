package fr.blockpuzzle.game

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.random.Random

private val Bg = Color(0xFF101522)
private val Panel = Color(0xFF1A2335)
private val Empty = Color(0xFF273247)
private val Palette = listOf(
    Color(0xFF4CC9F0), Color(0xFFFFB703), Color(0xFFFB7185),
    Color(0xFF8B5CF6), Color(0xFF34D399), Color(0xFFF97316)
)
private val Shapes = listOf(
    listOf(0 to 0),
    listOf(0 to 0, 1 to 0),
    listOf(0 to 0, 1 to 0, 2 to 0),
    listOf(0 to 0, 0 to 1, 1 to 1),
    listOf(0 to 0, 1 to 0, 0 to 1, 1 to 1),
    listOf(0 to 0, 0 to 1, 0 to 2, 1 to 2),
    listOf(0 to 0, 1 to 0, 2 to 0, 1 to 1),
    listOf(0 to 0, 1 to 0, 2 to 0, 3 to 0),
    listOf(0 to 0, 0 to 1, 0 to 2, 0 to 3),
    listOf(0 to 0, 1 to 0, 2 to 0, 0 to 1, 1 to 1, 2 to 1)
)

private data class Piece(val cells: List<Pair<Int, Int>>, val color: Int)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { BlockPuzzleApp() }
    }
}

@Composable
private fun BlockPuzzleApp() {
    val board = remember { mutableStateListOf<Int>().apply { repeat(100) { add(-1) } } }
    var pieces by remember { mutableStateOf(newPieces()) }
    var selected by remember { mutableIntStateOf(-1) }
    var score by remember { mutableIntStateOf(0) }
    var best by remember { mutableIntStateOf(0) }
    var gameOver by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Choisis une pièce, puis une case de départ.") }

    fun canPlace(piece: Piece, row: Int, col: Int): Boolean =
        piece.cells.all { (x, y) ->
            val r = row + y
            val c = col + x
            r in 0..9 && c in 0..9 && board[r * 10 + c] == -1
        }

    fun hasAnyMove(list: List<Piece>): Boolean = list.any { p ->
        (0..9).any { r -> (0..9).any { c -> canPlace(p, r, c) } }
    }

    fun reset() {
        repeat(100) { board[it] = -1 }
        pieces = newPieces()
        selected = -1
        score = 0
        gameOver = false
        message = "Nouvelle partie !"
    }

    fun place(row: Int, col: Int) {
        if (gameOver || selected !in pieces.indices) return
        val piece = pieces[selected]
        if (!canPlace(piece, row, col)) {
            message = "Cette pièce ne rentre pas ici."
            return
        }
        piece.cells.forEach { (x, y) -> board[(row + y) * 10 + col + x] = piece.color }
        score += piece.cells.size
        val clearRows = (0..9).filter { r -> (0..9).all { c -> board[r * 10 + c] != -1 } }
        val clearCols = (0..9).filter { c -> (0..9).all { r -> board[r * 10 + c] != -1 } }
        val cleared = (clearRows.size + clearCols.size)
        if (cleared > 0) {
            clearRows.forEach { r -> (0..9).forEach { c -> board[r * 10 + c] = -1 } }
            clearCols.forEach { c -> (0..9).forEach { r -> board[r * 10 + c] = -1 } }
            score += cleared * 10 + (if (cleared > 1) cleared * 5 else 0)
            message = "Bien joué ! $cleared ligne(s)/colonne(s) effacée(s)."
        } else message = "Pièce placée !"
        best = maxOf(best, score)
        val updated = pieces.toMutableList()
        updated.removeAt(selected)
        if (updated.isEmpty()) updated.addAll(newPieces())
        pieces = updated
        selected = -1
        if (!hasAnyMove(pieces)) {
            gameOver = true
            message = "Plus aucun coup possible."
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        background = Bg, surface = Panel, primary = Color(0xFF4CC9F0),
        onBackground = Color.White, onSurface = Color.White
    )) {
        Column(
            modifier = Modifier.fillMaxSize().background(Bg).padding(horizontal = 16.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("BLOCK PUZZLE", fontSize = 27.sp, fontWeight = FontWeight.Black, color = Color.White)
            Text("Place les blocs • complète les lignes", color = Color(0xFFAAB6CC), fontSize = 13.sp)
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard("SCORE", score.toString(), Modifier.weight(1f))
                StatCard("RECORD", best.toString(), Modifier.weight(1f))
            }
            Spacer(Modifier.height(18.dp))
            Text(message, color = Color(0xFFD4DCEC), fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))
            Column(
                modifier = Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(14.dp)).padding(7.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                repeat(10) { r ->
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        repeat(10) { c ->
                            val value = board[r * 10 + c]
                            Box(
                                modifier = Modifier.weight(1f).aspectRatio(1f)
                                    .background(if (value == -1) Empty else Palette[value], RoundedCornerShape(4.dp))
                                    .border(1.dp, Color(0xFF344158), RoundedCornerShape(4.dp))
                                    .clickable { place(r, c) }
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
            Text("TES PIÈCES", color = Color(0xFFAAB6CC), fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pieces.forEachIndexed { index, piece ->
                    Column(
                        modifier = Modifier.weight(1f).height(104.dp)
                            .background(if (selected == index) Color(0xFF30445F) else Panel, RoundedCornerShape(12.dp))
                            .border(if (selected == index) 2.dp else 1.dp,
                                if (selected == index) Color(0xFF4CC9F0) else Color(0xFF344158),
                                RoundedCornerShape(12.dp))
                            .clickable { if (!gameOver) selected = index }
                            .padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        val maxX = (piece.cells.maxOfOrNull { it.first } ?: 0) + 1
                        val maxY = (piece.cells.maxOfOrNull { it.second } ?: 0) + 1
                        repeat(maxY) { y ->
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                repeat(maxX) { x ->
                                    val filled = piece.cells.any { it.first == x && it.second == y }
                                    Box(Modifier.size(12.dp).background(
                                        if (filled) Palette[piece.color] else Color.Transparent,
                                        RoundedCornerShape(3.dp)
                                    ))
                                }
                            }
                            Spacer(Modifier.height(3.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            if (gameOver) {
                Text("PARTIE TERMINÉE", color = Color(0xFFFFB703), fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
            }
            Button(onClick = { reset() }, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CC9F0), contentColor = Bg),
                shape = RoundedCornerShape(12.dp)) {
                Text("NOUVELLE PARTIE", fontWeight = FontWeight.Black)
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.background(Panel, RoundedCornerShape(12.dp)).padding(14.dp)) {
        Text(label, color = Color(0xFFAAB6CC), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text(value, color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Black)
    }
}

private fun newPieces(): List<Piece> = List(3) {
    Piece(Shapes[Random.nextInt(Shapes.size)], Random.nextInt(Palette.size))
}
