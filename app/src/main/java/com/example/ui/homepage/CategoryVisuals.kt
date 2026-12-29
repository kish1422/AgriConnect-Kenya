package com.example.ui.homepage

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Agriculture
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Egg
import androidx.compose.material.icons.rounded.Grass
import androidx.compose.material.icons.rounded.LocalFlorist
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.domain.model.ProduceCategory

fun ProduceCategory.icon(): ImageVector = when (this) {
    ProduceCategory.VEGETABLES -> Icons.Rounded.Eco
    ProduceCategory.FRUITS -> Icons.Rounded.Spa
    ProduceCategory.CEREALS_AND_GRAINS -> Icons.Rounded.Grass
    ProduceCategory.TUBERS -> Icons.Rounded.Agriculture
    ProduceCategory.POULTRY -> Icons.Rounded.Egg
    ProduceCategory.DAIRY -> Icons.Rounded.WaterDrop
    ProduceCategory.LIVESTOCK -> Icons.Rounded.Pets
    ProduceCategory.SEEDS_AND_SEEDLINGS -> Icons.Rounded.LocalFlorist
    ProduceCategory.INPUTS -> Icons.Rounded.Science
}
