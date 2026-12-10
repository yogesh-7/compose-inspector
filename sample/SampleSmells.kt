package com.example.sample

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat

// ============================================================
// SAMPLE FILE: Open this in the sandbox IDE to test inspections
// ============================================================

// ─── 1. MODIFIER ORDER SMELL ────────────────────────────────
// ⚠️ background() before clip() → background won't respect rounded corners
@Composable
fun ModifierOrderSmell() {
    Box(
        modifier = Modifier
            .background(Color.Red)       // ← WARNING: should come after clip()
            .clip(RoundedCornerShape(12.dp))
    )
}

// ─── 2. CONFLICTING MODIFIER SMELL ──────────────────────────
// ⚠️ fillMaxWidth() + width() → width becomes ineffective
@Composable
fun ConflictingModifierSmell() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .width(120.dp)               // ← WARNING: ineffective after fillMaxWidth()
    )
}

// ─── 3. DUPLICATE MODIFIER SMELL ────────────────────────────
// ⚠️ Multiple consecutive padding modifiers
@Composable
fun DuplicateModifierSmell() {
    Box(
        modifier = Modifier
            .padding(16.dp)
            .padding(8.dp)               // ← WEAK WARNING: duplicate padding
    )
}

// ─── 4. MUTABLE COLLECTION PARAM SMELL ──────────────────────
// ⚠️ Mutable collections cause unstable recompositions
@Composable
fun MutableCollectionSmell() {
    val items = mutableListOf("a", "b", "c")  // ← WARNING: use listOf() instead
    val map = mutableMapOf("key" to "value")  // ← WARNING: use mapOf() instead

    ItemList(items = items)
}

@Composable
fun ItemList(items: MutableList<String>) {    // ← WARNING: MutableList param type
    items.forEach { Text(it) }
}

// ─── 5. UNREMEMBERED OBJECT SMELL ───────────────────────────
// ⚠️ Expensive objects recreated on every recomposition
@Composable
fun UnrememberedObjectSmell() {
    val formatter = SimpleDateFormat("yyyy-MM-dd")  // ← WARNING: wrap with remember {}
    val regex = Regex("[a-z]+")                      // ← WARNING: wrap with remember {}

    Text(formatter.format(System.currentTimeMillis()))
}

// ─── 6. UNSTABLE LAMBDA SMELL ───────────────────────────────
// ⚠️ Lambda capturing mutable state
@Composable
fun UnstableLambdaSmell() {
    val count = remember { mutableStateOf(0) }

    ChildComposable(
        onClick = { count.value++ }  // ← WEAK WARNING: callback captures mutable state
    )

    Column { Text("Count: ${count.value}") }  // ✅ no warning: Column is inline, content is composable
}

@Composable
fun ChildComposable(onClick: () -> Unit) {
    Button(onClick = onClick) { Text("Click") }
}

// ─── 7. EXCESSIVE PARAMETERS SMELL ──────────────────────────
// ⚠️ Too many parameters (> 8)
@Composable
fun ExcessiveParamsSmell(             // ← WEAK WARNING: 10 params, consider state class
    title: String,
    subtitle: String,
    description: String,
    imageUrl: String,
    price: Double,
    currency: String,
    rating: Float,
    reviewCount: Int,
    isAvailable: Boolean,
    onAddToCart: () -> Unit
) {
    Column {
        Text(title)
        Text(subtitle)
        Text(description)
        Text("$currency $price")
        Text("Rating: $rating ($reviewCount reviews)")
        if (isAvailable) {
            Button(onClick = onAddToCart) { Text("Add to Cart") }
        }
    }
}

// ─── 8. COMPOSABLE COMPLEXITY SMELL ─────────────────────────
// ⚠️ High complexity score (many params + remember + side-effects + nesting)
@Composable
fun ComplexScreenSmell(               // ← WARNING: complexity RED
    param1: String,
    param2: String,
    param3: String,
    param4: Int,
    param5: Boolean,
    param6: Float,
    param7: String,
    param8: String,
    param9: () -> Unit,
    param10: () -> Unit,
    param11: () -> Unit
) {
    val state1 = remember { mutableStateOf("") }
    val state2 = remember { mutableStateOf(0) }
    val state3 = remember { mutableStateOf(false) }
    val state4 = remember { mutableStateOf(0f) }
    val state5 = remember { mutableStateOf<List<String>>(emptyList()) }
    val state6 = remember { mutableStateOf("") }

    LaunchedEffect(Unit) { /* load data */ }
    LaunchedEffect(param1) { /* reload on param change */ }
    LaunchedEffect(param4) { /* another effect */ }
    LaunchedEffect(param5) { /* yet another effect */ }

    if (param5) {
        Column {
            Row {
                Box {
                    Card {
                        Column {
                            Row {
                                Text("Very deeply nested")  // ← Deep nesting
                            }
                        }
                    }
                }
            }
        }
    }

    when {
        state1.value.isEmpty() -> Text("Loading...")
        state2.value > 0 -> Text("Count: ${state2.value}")
        state3.value -> Text("Active")
        else -> Text("Default")
    }
}

// ─── 9. DEEP NESTING SMELL ──────────────────────────────────
// ⚠️ Nesting depth > 5
@Composable
fun DeepNestingSmell() {              // ← WEAK WARNING: nesting depth 7
    Scaffold {
        Column {
            Row {
                Box {
                    Card {
                        Column {
                            Row {
                                Text("Way too deep!")
                            }
                        }
                    }
                }
            }
        }
    }
}

// ─── 10. LAZY ITEM KEYS SMELL ───────────────────────────────
// ⚠️ items() without key / contentType, unstable keys
@Composable
fun LazyKeysSmell(posts: List<Post>) {
    LazyColumn {
        items(posts) { PostRow(it) }                                   // ← WARNING: no key or contentType
        items(posts, key = { it.hashCode() }, contentType = { 0 }) {   // ← WARNING: hashCode() key
            PostRow(it)
        }
        items(posts, key = { it.id }, contentType = { it.type }) {     // ✅
            PostRow(it)
        }
    }
}

// ─── 11. LAZY ITEM CONTENT SMELL ────────────────────────────
// ⚠️ Work that runs once per item, or fires for pre-fetched items
@Composable
fun LazyItemContentSmell(posts: List<Post>) {
    LazyColumn {
        items(posts, key = { it.id }, contentType = { it.type }) { post ->
            val index = posts.indexOf(post)           // ← WEAK WARNING: use itemsIndexed
            val context = LocalContext.current        // ← WEAK WARNING: read once in the parent
            LaunchedEffect(post.id) { logImpression(post) }  // ← WEAK WARNING: pre-fetch impressions
            PostRow(post)
        }
    }
}

// ─── 12. ANIMATED VALUE IN COMPOSITION SMELL ────────────────
// ⚠️ Recomposes on every animation frame
@Composable
fun AnimatedValueSmell(visible: Boolean) {
    val alpha by animateFloatAsState(if (visible) 1f else 0f)
    Box(Modifier.alpha(alpha))                         // ← WARNING: use graphicsLayer { this.alpha = alpha }
    Box(Modifier.graphicsLayer { this.alpha = alpha }) // ✅
}

// ─── 13. REMEMBER WITHOUT KEYS SMELL ────────────────────────
// ⚠️ Keeps the first value when the parameter changes
@Composable
fun RememberKeysSmell(timestamp: Long) {
    val label = remember { formatDate(timestamp) }     // ← WARNING: 💡 Add keys: remember(timestamp)
    Text(label)
}

// ─── 14. STATE DERIVATION SMELL ─────────────────────────────
@Composable
fun StateDerivationSmell(posts: List<Post>) {
    val count by remember { derivedStateOf { posts.size } }  // ← WEAK WARNING: read posts.size directly
    Text("$count posts")
}

// ─── 15. EFFECT USAGE SMELL ─────────────────────────────────
@Composable
fun EffectUsageSmell() {
    LaunchedEffect(Unit) { loadProfile() }
    LaunchedEffect(Unit) { loadFeed() }          // ← WEAK WARNING: combine with the one above
    DisposableEffect(Unit) {                     // ← WEAK WARNING: empty onDispose, use SideEffect
        logScreenView()
        onDispose { }
    }
}

// ─── 16. LEGACY MODIFIER API SMELL ──────────────────────────
fun Modifier.highlight(): Modifier = composed {  // ← WEAK WARNING: migrate to Modifier.Node
    background(Color.Yellow)
}
