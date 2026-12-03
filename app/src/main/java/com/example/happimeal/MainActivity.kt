package com.example.happimeal

import android.Manifest
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.DynamicDrawableSpan
import android.text.style.ImageSpan
import android.view.LayoutInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.view.GravityCompat
import androidx.drawerlayout.widget.DrawerLayout
import com.facebook.login.LoginManager
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.navigation.NavigationView
import com.google.firebase.auth.FirebaseAuth
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import java.io.File

/** Card-style row for each suggested meal. */
class MealAdapter(context: Context, private val items: MutableList<Match>) :
    ArrayAdapter<Match>(context, 0, items) {

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val view = convertView
            ?: LayoutInflater.from(context).inflate(R.layout.item_meal, parent, false)
        val m = items[position]
        val pct = (m.ratio * 100).toInt()

        view.findViewById<TextView>(R.id.tvName).text = m.recipe.name
        view.findViewById<TextView>(R.id.tvPercent).apply {
            text = "$pct% match"
            setTextColor(
                when {
                    pct == 100 -> Color.parseColor("#2E7D32")
                    pct >= 50 -> Color.parseColor("#EF6C00")
                    else -> ContextCompat.getColor(context, R.color.text_gray)
                }
            )
        }
        view.findViewById<TextView>(R.id.tvMissing).text =
            if (m.missing.isEmpty()) "✅ You have everything!"
            else "Missing: ${m.missing.joinToString(", ")}"
        return view
    }
}

class MainActivity : AppCompatActivity() {

    private val ingredients = mutableListOf<String>()
    private val matches = mutableListOf<Match>()

    private lateinit var mealAdapter: MealAdapter
    private lateinit var input: EditText
    private lateinit var emptyText: TextView
    private lateinit var noIngredientsText: TextView
    private lateinit var chipGroup: ChipGroup
    private lateinit var drawerLayout: DrawerLayout
    private lateinit var pbLoading: ProgressBar

    private val labeler by lazy { ImageLabeling.getClient(ImageLabelerOptions.DEFAULT_OPTIONS) }

    // Opens our in-app camera screen (CameraActivity) and receives the saved photo path.
    private val cameraLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                val path = result.data?.getStringExtra(CameraActivity.EXTRA_PHOTO_PATH)
                if (path != null) analyzeUri(Uri.fromFile(File(path)))
            }
        }

    private val pickPhoto =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) analyzeUri(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        
        createNotificationChannel()
        requestNotificationPermission()

        // Restore our state perfectly ONLY if the OS killed it to save RAM in background!
        // If the user officially closed it by swiping, this will simply be empty.
        savedInstanceState?.let {
            val savedIngs = it.getStringArrayList("SAVED_INGREDIENTS")
            if (savedIngs != null) {
                ingredients.clear()
                ingredients.addAll(savedIngs)
            }
            
            if (ingredients.isNotEmpty()) {
                matches.clear()
                matches.addAll(RecipeRepository.suggest(ingredients))
            }
        }

        drawerLayout = findViewById(R.id.drawerLayout)
        // Set up TopAppBar to open drawer
        val topAppBar = findViewById<MaterialToolbar>(R.id.topAppBar)
        topAppBar.setNavigationOnClickListener {
            drawerLayout.openDrawer(GravityCompat.START)
        }

        val navigationView = findViewById<NavigationView>(R.id.navigationView)
        val headerView = navigationView.getHeaderView(0)
        val btnEditProfile = headerView.findViewById<View>(R.id.btnEditProfile)

        btnEditProfile.setOnClickListener {
            drawerLayout.closeDrawer(GravityCompat.START)
            startActivity(Intent(this, ProfileActivity::class.java))
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        }

        navigationView.setNavigationItemSelectedListener { menuItem ->
            when (menuItem.itemId) {
                R.id.nav_profile -> {
                    startActivity(Intent(this, ProfileActivity::class.java))
                    overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
                }
                R.id.nav_settings -> {
                    startActivity(Intent(this, SettingsActivity::class.java))
                    overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
                }
                R.id.nav_logout -> {
            
                    // 1. Sign out from Firebase
                    FirebaseAuth.getInstance().signOut()
                    
                    // 2. Disconnect Facebook Login Session
                    LoginManager.getInstance().logOut()
                    
                    // 3. Clear our local SharedPreferences (Guest mode, saved names, local history, etc)
                    val prefs = getSharedPreferences("HappiMealPrefs", MODE_PRIVATE)
                    prefs.edit().remove("USERNAME").remove("EMAIL").apply()
                    HistoryManager.clearHistory(this)
                    
                    // 4. Return to Login Page
                    val intent = Intent(this, LoginActivity::class.java).apply {
                        // Clear the entire activity stack so they can't hit the back button
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    }
                    startActivity(intent)
                    overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
                    finish()
                }
            }
            drawerLayout.closeDrawer(GravityCompat.START)
            true
        }

        val bottomNavigationView = findViewById<BottomNavigationView>(R.id.bottomNavigationView)
        bottomNavigationView.setOnItemSelectedListener { menuItem ->
            when (menuItem.itemId) {
                R.id.bottom_nav_home -> true
                R.id.bottom_nav_history -> {
                    startActivity(Intent(this, HistoryActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                    })
                    overridePendingTransition(0, 0)
                    true
                }
                else -> false
            }
        }
        bottomNavigationView.setOnItemReselectedListener { spinIcon(it) }

        input = findViewById(R.id.etIngredient)
        emptyText = findViewById(R.id.tvEmpty)
        noIngredientsText = findViewById(R.id.tvNoIngredients)
        chipGroup = findViewById(R.id.chipGroup)
        pbLoading = findViewById(R.id.pbLoading)
        val resultList = findViewById<ListView>(R.id.lvResults)

        mealAdapter = MealAdapter(this, matches)
        resultList.adapter = mealAdapter

        findViewById<Button>(R.id.btnAdd).setOnClickListener { addFromInput() }
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                addFromInput()
                true
            } else false
        }

        findViewById<Button>(R.id.btnCamera).setOnClickListener {
            cameraLauncher.launch(Intent(this, CameraActivity::class.java))
        }
        findViewById<Button>(R.id.btnGallery).setOnClickListener { pickPhoto.launch("image/*") }
        findViewById<Button>(R.id.btnClear).setOnClickListener {
            ingredients.clear()
            refresh()
        }
        
        findViewById<Button>(R.id.btnFindRecipes).setOnClickListener {
            if (ingredients.isEmpty()) {
                toast("Please add some ingredients first!")
            } else {
                fetchOnlineRecipes()
            }
        }

        resultList.setOnItemClickListener { _, _, pos, _ ->
            val m = matches[pos]
            HistoryManager.saveToHistory(this@MainActivity, m) // Save to history
            val intent = Intent(this, RecipeDetailActivity::class.java).apply {
                putExtra("NAME", m.recipe.name)
                putExtra("TIME", m.recipe.time)
                putExtra("DIFFICULTY", m.recipe.difficulty)
                putStringArrayListExtra("HAVE", ArrayList(m.have))
                putStringArrayListExtra("MISSING", ArrayList(m.missing))
                putExtra("STEPS", m.recipe.steps)
            }
            startActivity(intent)
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        }

        refresh()
    }

    private fun addFromInput() {
        val text = input.text.toString()
        if (text.isNotBlank()) {
            text.split(",").forEach { addIngredient(it) }
            input.text.clear()
            refresh()
        }
    }

    /** Adds one ingredient if it's not blank or a duplicate. Returns true if added. */
    private fun addIngredient(raw: String): Boolean {
        val name = raw.trim().lowercase()
        if (name.isEmpty()) return false
        val key = RecipeRepository.normalize(name)
        if (ingredients.any { RecipeRepository.normalize(it) == key }) return false
        ingredients.add(name)
        return true
    }

    private fun analyzeUri(uri: Uri) {
        try {
            analyze(InputImage.fromFilePath(this, uri))
        } catch (e: Exception) {
            toast("Could not read image")
        }
    }

    private fun analyze(image: InputImage) {
        toast("Analyzing photo...")
        labeler.process(image)
            .addOnSuccessListener { labels ->
                val detected = labels.filter { it.confidence >= 0.5f }.map { it.text }
                val added = detected.filter {
                    RecipeRepository.normalize(it) in RecipeRepository.knownIngredients && addIngredient(it)
                }
                refresh()
                val msg = if (added.isNotEmpty()) "Added: ${added.joinToString(", ")}"
                else "No known ingredients found. Detected: ${detected.joinToString(", ").ifEmpty { "nothing" }}. Add manually instead."
                AlertDialog.Builder(this)
                    .setTitle("Photo result")
                    .setMessage(msg + "\n\nPhoto detection is approximate - tap a chip to remove wrong ones, or type missing ones.")
                    .setPositiveButton("OK", null)
                    .show()
            }
            .addOnFailureListener { toast("Photo analysis failed: ${it.message}") }
    }

    override fun onResume() {
        super.onResume()
        val bottomNavigationView = findViewById<BottomNavigationView>(R.id.bottomNavigationView)
        bottomNavigationView.selectedItemId = R.id.bottom_nav_home
        bottomNavigationView.post {
            spinIcon(bottomNavigationView.menu.findItem(R.id.bottom_nav_home))
        }
        
        // Header logo sliding animation when returning to Home
        val ivLogo = findViewById<ImageView>(R.id.ivHeaderLogo)
        val tvTitle = findViewById<TextView>(R.id.tvHeaderTitle)

        ivLogo.translationX = 60f
        tvTitle.alpha = 0f
        tvTitle.visibility = View.VISIBLE

        val moveLogo = ObjectAnimator.ofFloat(ivLogo, View.TRANSLATION_X, 60f, 0f).apply {
            duration = 600
            interpolator = DecelerateInterpolator()
        }
        val fadeText = ObjectAnimator.ofFloat(tvTitle, View.ALPHA, 0f, 1f).apply {
            duration = 600
        }

        val animatorSet = AnimatorSet()
        animatorSet.playTogether(moveLogo, fadeText)
        animatorSet.start()

        updateNavHeader()
    }

    // Explicitly lock the screen UI so that Notifications don't reset it
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        
        // This came from a notification pulling the backgrounded app forward!
        // We explicitly tell the list exactly what is already loaded!
        mealAdapter.notifyDataSetChanged()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        // If Android OS puts this in the background, save our ingredients explicitly!
        outState.putStringArrayList("SAVED_INGREDIENTS", ArrayList(ingredients))
    }

    private fun updateNavHeader() {
        val navigationView = findViewById<NavigationView>(R.id.navigationView)
        val headerView = navigationView.getHeaderView(0)
        val tvHeaderName = headerView.findViewById<TextView>(R.id.tvHeaderName)
        val tvHeaderEmail = headerView.findViewById<TextView>(R.id.tvHeaderEmail)
        val ivAvatar = headerView.findViewById<ImageView>(R.id.ivAvatar)

        val prefs = getSharedPreferences("HappiMealPrefs", MODE_PRIVATE)
        val username = prefs.getString("USERNAME", "Guest") ?: "Guest"
        val isGuest = username.contains("Guest", ignoreCase = true)

        tvHeaderName.text = username
        tvHeaderEmail.text = if (isGuest) "Not logged in" else prefs.getString("EMAIL", "guest@example.com")

        // Update greeting on Main Screen
        val tvGreeting = findViewById<TextView>(R.id.tvGreeting)
        tvGreeting?.text = "Hello, $username!"

        // Disable profile navigation if guest
        val navMenu = navigationView.menu
        val profileItem = navMenu.findItem(R.id.nav_profile)
        profileItem?.isEnabled = !isGuest

        val avatarFile = File(filesDir, "avatar.jpg")
        if (!isGuest && avatarFile.exists()) {
            ivAvatar.setImageURI(null) // force refresh layout
            ivAvatar.setImageURI(Uri.fromFile(avatarFile))
        } else {
            ivAvatar.setImageResource(R.drawable.ic_account_circle)
        }
    }

    private fun refresh() {
        // Rebuild ingredient chips
        chipGroup.removeAllViews()
        ingredients.toList().forEach { name ->
            val chip = Chip(this).apply {
                text = name
                isCloseIconVisible = true
                setOnClickListener { ingredients.remove(name); refresh() }
                setOnCloseIconClickListener { ingredients.remove(name); refresh() }
            }
            chipGroup.addView(chip)
        }
        noIngredientsText.visibility = if (ingredients.isEmpty()) View.VISIBLE else View.GONE

        // Rebuild meal suggestions using local RecipeRepository
        matches.clear()
        matches.addAll(RecipeRepository.suggest(ingredients))
        mealAdapter.notifyDataSetChanged()
        emptyText.text = when {
            ingredients.isEmpty() -> "Add ingredients to get meal suggestions."
            matches.isEmpty() -> "No meals found for these ingredients."
            else -> ""
        }
    }

    private fun fetchOnlineRecipes() {
        if (ingredients.isEmpty()) return
        val queryStr = ingredients.joinToString(", ")
        pbLoading.visibility = View.VISIBLE
        RecipeRepository.fetchLlmRecipe(queryStr) { llmRecipes ->
            runOnUiThread {
                pbLoading.visibility = View.GONE
                if (llmRecipes.isNotEmpty()) {
                    RecipeRepository.updateLlmCache(llmRecipes)
                    matches.clear()
                    matches.addAll(RecipeRepository.suggest(ingredients))
                    mealAdapter.notifyDataSetChanged()
                    emptyText.text = if (matches.isEmpty()) "No meals found for these ingredients." else ""
                    
                    toast("Found ${llmRecipes.size} new recipes!")
                    sendRecipeNotification(llmRecipes)
                } else {
                    toast("No new recipes found online.")
                }
            }
        }
    }

    private fun toast(msg: String) {
        val span = SpannableStringBuilder("   $msg")
        val drawable = ContextCompat.getDrawable(this, R.drawable.app_logo)
        if (drawable != null) {
            val size = (18 * resources.displayMetrics.density).toInt()
            drawable.setBounds(0, 0, size, size)
            val imageSpan = ImageSpan(drawable, DynamicDrawableSpan.ALIGN_BOTTOM)
            span.setSpan(imageSpan, 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        Toast.makeText(this, span, Toast.LENGTH_SHORT).show()
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this,     Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "Recipe Alerts"
            val descriptionText = "Notifications for found recipes"
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel("HAPPIMEAL_RECIPES", name, importance).apply {
                description = descriptionText
                enableVibration(true)
            }
            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager?.createNotificationChannel(channel)
        }
    }

    private fun sendRecipeNotification(recipes: List<Recipe>) {
        val prefs = getSharedPreferences("HappiMealPrefs", MODE_PRIVATE)
        val isNotifEnabled = prefs.getBoolean("NOTIFICATIONS_ENABLED", true)
        if (!isNotifEnabled || recipes.isEmpty()) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestNotificationPermission()
                return
            }
        }

        val intent = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        
        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val recipeNames = recipes.map { it.name }
        val shortSummary = "Found ${recipes.size} new recipes: ${recipeNames.joinToString(", ")}"

        val expandedList = StringBuilder("Found ${recipes.size} new recipes:\n")
        recipeNames.forEach { name ->
            expandedList.append("• ").append(name).append("\n")
        }

        val builder = NotificationCompat.Builder(this, "HAPPIMEAL_RECIPES")
            .setSmallIcon(R.drawable.ic_food)
            .setContentTitle("HappiMeal")
            .setContentText(shortSummary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(expandedList.toString().trim()))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)

        val notificationManager = NotificationManagerCompat.from(this)
        try {
            notificationManager.notify(1001, builder.build())
        } catch (e: Exception) {
            // Missing POST_NOTIFICATIONS permission on Android 13+ or system block
        }
    }

    private fun spinIcon(item: MenuItem) {
        val nav = findViewById<BottomNavigationView>(R.id.bottomNavigationView)
        val itemView = nav.findViewById<View>(item.itemId)
        val iconView = itemView?.findViewById<ImageView>(com.google.android.material.R.id.navigation_bar_item_icon_view)
        
        // Cancel any ongoing animation and reset rotation to perfectly flat
        iconView?.animate()?.cancel()
        iconView?.rotation = 0f
        
        // Animate a full 360-degree rotation and ensure it snaps back to 0 at the end
        iconView?.animate()?.rotation(360f)?.setDuration(500)?.withEndAction {
            iconView.rotation = 0f
        }?.start()
    }
}