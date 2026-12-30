"""Builds core/database/src/main/assets/recipes.json from the compact recipe list below.

Every recipe is original and written for the air fryer. Macros are per serving, estimated from
standard Indian food tables (IFCT 2017 style values); they are estimates, not lab values.
Ingredient format: "quantity name|pantry-key" with an optional "|o" for optional items.
A step may end with "[[N]]" to attach an N-minute timer.
"""
import json, re, pathlib

OUT = pathlib.Path(__file__).resolve().parents[1] / "core/database/src/main/assets/recipes.json"

recipes = []

def R(id, name, desc, meals, diet, cat, serves, prep, cook, kcal, p, c, f, ing, steps, af, tags=(), cuisine="Indian"):
    temp, mins, tray, preheat, flip = af
    items = []
    for line in ing.split(";"):
        parts = [x.strip() for x in line.split("|")]
        qty_name, key = parts[0], parts[1]
        items.append({"text": qty_name, "key": key, "optional": len(parts) > 2 and parts[2] == "o"})
    st = []
    for s in steps:
        m = re.search(r"\[\[(\d+)\]\]\s*$", s)
        st.append({"text": re.sub(r"\s*\[\[\d+\]\]\s*$", "", s), "timerSec": int(m.group(1)) * 60 if m else None})
    recipes.append({
        "id": id, "name": name, "description": desc, "cuisine": cuisine,
        "mealTypes": meals, "diet": diet, "category": cat,
        "servings": serves, "prepMin": prep, "cookMin": cook,
        "kcal": kcal, "proteinG": p, "carbsG": c, "fatG": f,
        "ingredients": items, "steps": st,
        "airFryer": {"tempC": temp, "minutes": mins, "tray": tray, "preheat": preheat, "flipAtMin": flip},
        "tags": list(tags),
    })

L, D, S, B = "LUNCH", "DINNER", "SNACK", "BREAKFAST"

# ---------------- Vegetarian ----------------
R("paneer-tikka", "Paneer tikka", "Smoky, charred paneer and peppers in a thick curd marinade.", [L, D, S], "VEG", "STARTER", 2, 25, 12, 310, 19, 11, 21,
  "200 g paneer|paneer; 1 capsicum|capsicum; 1 onion|onion; 4 tbsp thick curd|curd; 1 tbsp besan|besan; 1 tsp ginger-garlic paste|ginger_garlic; 1 tsp kashmiri chilli, garam masala, chaat masala|spices; 1 tsp oil|oil; salt|salt",
  ["Cube the paneer, capsicum and onion into 2 cm pieces.", "Mix curd, besan, ginger-garlic, spices, salt and oil into a thick marinade.", "Coat everything and rest. [[20]]", "Thread onto skewers or lay on the tray, spray lightly with oil.", "Air fry, turning halfway, until the edges char. [[12]]", "Finish with chaat masala and lemon."],
  (200, 12, True, True, 6), ["high-protein", "party"])
R("tandoori-gobi", "Tandoori gobi", "Cauliflower florets roasted in a tangy tandoori coat.", [L, D, S], "VEG", "STARTER", 2, 15, 16, 150, 6, 15, 7,
  "1 small cauliflower|cauliflower; 4 tbsp curd|curd; 1 tbsp besan|besan; 1 tsp ginger-garlic paste|ginger_garlic; 1 tsp kashmiri chilli, garam masala|spices; 1 tsp oil|oil; salt|salt; lemon|lemon|o",
  ["Cut cauliflower into medium florets, blanch 2 minutes and drain well.", "Whisk curd, besan, ginger-garlic, spices, oil and salt.", "Toss florets in the marinade and rest. [[15]]", "Air fry in one layer, shaking halfway. [[16]]", "Squeeze over lemon and serve with mint chutney."],
  (190, 16, False, True, 8), ["low-cal"])
R("aloo-tikki", "Aloo tikki", "Crisp potato patties with peas, made with a teaspoon of oil.", [S, L], "VEG", "SNACK", 3, 20, 14, 180, 4, 30, 5,
  "3 boiled potatoes|potato; 1/2 cup peas|peas|o; 2 tbsp poha or breadcrumbs|poha; 1 green chilli|green_chilli|o; coriander leaves|coriander|o; 1 tsp chaat masala, cumin|spices; 1 tsp oil|oil; salt|salt",
  ["Mash potatoes with peas, poha, chilli, coriander, spices and salt.", "Shape 6 patties about 1.5 cm thick.", "Brush both sides with oil.", "Air fry, flipping halfway, until golden. [[14]]", "Serve with green chutney or as a chaat with curd."],
  (200, 14, False, True, 7), ["kids"])
R("masala-chana", "Crunchy masala chana", "Roasted chickpeas: a high-fibre, high-protein snack jar filler.", [S], "VEGAN", "SNACK", 3, 5, 18, 170, 8, 24, 4,
  "1 can (240 g) boiled chickpeas|chickpeas; 1 tsp oil|oil; 1 tsp chaat masala, chilli, amchur|spices; salt|salt",
  ["Drain and pat the chickpeas completely dry.", "Toss with oil, spices and salt.", "Air fry, shaking every 5 minutes, until crunchy. [[18]]", "Cool fully before storing; they crisp up more as they cool."],
  (190, 18, False, False, 9), ["high-fibre", "meal-prep"])
R("hara-bhara-kabab", "Hara bhara kabab", "Spinach, peas and potato kababs with a cashew in the middle.", [S, D], "VEG", "STARTER", 3, 25, 14, 190, 6, 26, 7,
  "1 cup blanched spinach|spinach; 1/2 cup peas|peas; 2 boiled potatoes|potato; 2 tbsp besan, roasted|besan; 6 cashews|cashew|o; 1 green chilli|green_chilli|o; 1 tsp ginger|ginger_garlic; 1 tsp garam masala|spices; 1 tsp oil|oil; salt|salt",
  ["Squeeze the spinach dry and pulse with peas, chilli and ginger.", "Mash in potatoes, roasted besan, garam masala and salt.", "Shape 9 small kababs and press a cashew into each.", "Brush with oil and air fry, flipping halfway. [[14]]"],
  (190, 14, False, True, 7), ["party"])
R("soya-tikka", "Soya chunk tikka", "Chewy soya chunks in tikka masala: 25 g protein a plate.", [L, D, S], "VEG", "STARTER", 2, 30, 12, 240, 26, 18, 7,
  "1 cup dry soya chunks|soya_chunks; 4 tbsp thick curd|curd; 1 onion|onion|o; 1 capsicum|capsicum|o; 1 tsp ginger-garlic paste|ginger_garlic; 1 tsp tikka masala, chilli|spices; 1 tsp oil|oil; salt|salt",
  ["Boil soya chunks for 5 minutes, rinse in cold water and squeeze dry.", "Marinate with curd, ginger-garlic, spices, oil and salt. [[20]]", "Add onion and capsicum chunks.", "Air fry, tossing halfway. [[12]]"],
  (200, 12, False, True, 6), ["high-protein", "budget"])
R("tandoori-mushroom", "Tandoori mushroom", "Juicy button mushrooms with a smoky masala crust.", [L, D, S], "VEG", "STARTER", 2, 15, 10, 120, 6, 9, 7,
  "250 g button mushrooms|mushroom; 3 tbsp curd|curd; 1 tbsp besan|besan; 1 tsp ginger-garlic paste|ginger_garlic; 1 tsp kashmiri chilli, garam masala|spices; 1 tsp oil|oil; salt|salt",
  ["Wipe mushrooms clean; leave them whole.", "Coat in curd, besan, ginger-garlic, spices, oil and salt. [[15]]", "Air fry until browned and juicy. [[10]]"],
  (200, 10, False, True, 5), ["low-cal", "keto"])
R("bharwa-shimla-mirch", "Bharwa shimla mirch", "Capsicums stuffed with spiced paneer bhurji.", [L, D], "VEG", "MAIN", 2, 15, 14, 280, 16, 12, 19,
  "2 large capsicums|capsicum; 150 g paneer|paneer; 1 onion|onion; 1 tomato|tomato; 1/2 tsp turmeric, chilli, garam masala|spices; 1 tsp oil|oil; salt|salt; coriander|coriander|o",
  ["Cut tops off the capsicums and scoop out seeds.", "Crumble paneer and mix with chopped onion, tomato, spices, salt and coriander.", "Stuff the capsicums firmly and rub the outside with oil.", "Air fry upright until the skins blister. [[14]]"],
  (180, 14, False, True, None), ["high-protein"])
R("bharwa-baingan", "Bharwa baingan", "Baby brinjals stuffed with peanut-coconut masala.", [L, D], "VEGAN", "MAIN", 2, 20, 15, 210, 6, 14, 15,
  "6 baby brinjals|brinjal; 2 tbsp roasted peanuts|peanut; 2 tbsp desiccated coconut|coconut|o; 1 tsp coriander-cumin powder, chilli, turmeric|spices; 1 tsp jaggery|jaggery|o; 1 tsp oil|oil; salt|salt",
  ["Slit brinjals in a cross, keeping the stem end joined.", "Grind peanuts, coconut, spices, jaggery and salt into a coarse masala.", "Stuff each brinjal and brush with oil.", "Air fry, turning halfway, until soft. [[15]]"],
  (180, 15, False, True, 8), [])
R("kurkure-bhindi", "Kurkure bhindi", "Crisp okra strips with besan and chaat masala.", [L, D, S], "VEGAN", "SIDE", 2, 10, 12, 140, 5, 16, 6,
  "250 g bhindi|okra; 2 tbsp besan|besan; 1 tbsp rice flour|rice_flour|o; 1 tsp chilli, chaat masala, amchur|spices; 1 tsp oil|oil; salt|salt",
  ["Wash and fully dry the okra, then slit lengthwise into strips.", "Toss with besan, rice flour, spices and salt; sprinkle a little water to coat.", "Spray with oil and air fry, shaking twice. [[12]]"],
  (190, 12, False, True, 6), ["side"])
R("air-fryer-samosa", "Air-fryer samosa", "Classic aloo samosa with a wheat crust, a fraction of the oil.", [S], "VEGAN", "SNACK", 4, 35, 16, 210, 5, 33, 6,
  "1 cup wheat flour|atta; 2 tsp oil (dough)|oil; 3 boiled potatoes|potato; 1/4 cup peas|peas|o; 1 tsp ajwain, cumin, garam masala, amchur|spices; 1 green chilli|green_chilli|o; salt|salt",
  ["Rub flour with oil, ajwain and salt, then knead a stiff dough. Rest. [[15]]", "Cook potatoes, peas, chilli and spices into a dry filling.", "Roll ovals, halve, shape cones, fill and seal with water.", "Brush with oil and air fry, flipping halfway. [[16]]"],
  (180, 16, False, True, 8), ["party"])
R("onion-pakoda", "Onion pakoda", "Crisp besan onion fritters without the kadhai.", [S], "VEGAN", "SNACK", 2, 10, 12, 190, 7, 24, 7,
  "2 onions, thinly sliced|onion; 1/2 cup besan|besan; 1 tbsp rice flour|rice_flour|o; 1 green chilli|green_chilli|o; 1/2 tsp ajwain, chilli|spices; 2 tsp oil|oil; salt|salt",
  ["Salt the onions and leave until they release water. [[10]]", "Add besan, rice flour, chilli and spices; mix with no extra water.", "Drop small clumps on a greased tray and spray with oil.", "Air fry, flipping once. [[12]]"],
  (190, 12, True, True, 6), ["monsoon"])
R("oats-masala-muffins", "Savoury oats muffins", "Veggie-loaded oats and curd muffins, great for breakfast boxes.", [B, S], "VEG", "BREAKFAST", 3, 10, 15, 200, 9, 26, 6,
  "1 cup oats, ground|oats; 1/2 cup curd|curd; 1/2 cup grated carrot and capsicum|carrot; 1 green chilli|green_chilli|o; 1/2 tsp eno or baking soda|baking_soda; 1 tsp mustard seeds, curry leaves|spices; 1 tsp oil|oil; salt|salt",
  ["Mix oats, curd, vegetables, chilli and salt into a thick batter. Rest. [[10]]", "Temper mustard and curry leaves in oil and stir in.", "Fold in eno and spoon into 6 silicone moulds.", "Air fry until a toothpick comes out clean. [[15]]"],
  (160, 15, False, True, None), ["meal-prep"])
R("shakarkandi-chaat", "Shakarkandi chaat", "Roasted sweet potato with lemon, chaat masala and pomegranate.", [S], "VEGAN", "SNACK", 2, 10, 18, 190, 3, 40, 2,
  "2 sweet potatoes|sweet_potato; 1 tsp oil|oil; 1 tsp chaat masala, roasted cumin|spices; lemon|lemon; pomegranate|pomegranate|o; coriander|coriander|o; salt|salt",
  ["Cube sweet potato into 2 cm pieces and toss with oil and salt.", "Air fry, shaking halfway, until edges caramelise. [[18]]", "Toss with chaat masala, cumin, lemon, pomegranate and coriander."],
  (200, 18, False, False, 9), ["pre-workout"])
R("bhutta-chaat", "Roasted corn chaat", "Charred sweet corn with lime, chilli and onion.", [S], "VEGAN", "SNACK", 2, 5, 12, 160, 5, 30, 3,
  "2 cups sweet corn kernels|corn; 1 onion|onion|o; 1 tomato|tomato|o; 1 tsp oil|oil; 1 tsp chaat masala, chilli|spices; lemon|lemon; salt|salt",
  ["Pat corn dry and toss with oil and salt.", "Air fry, shaking twice, until charred in spots. [[12]]", "Mix with chopped onion, tomato, spices and lemon."],
  (200, 12, False, False, 6), [])
R("paneer-kathi-roll", "Paneer kathi roll", "Tikka paneer and pickled onions rolled in a roti.", [L, D], "VEG", "MAIN", 2, 20, 10, 420, 22, 40, 19,
  "150 g paneer|paneer; 2 whole-wheat rotis|roti; 1 onion|onion; 3 tbsp curd|curd; 1 tsp tikka masala|spices; 1 tsp oil|oil; mint chutney|mint|o; vinegar|vinegar|o; salt|salt",
  ["Marinate paneer strips in curd, tikka masala, oil and salt. [[15]]", "Slice onion and soak in vinegar with a pinch of salt.", "Air fry the paneer, turning halfway. [[10]]", "Warm rotis, spread chutney, add paneer and onions, roll tight."],
  (200, 10, False, True, 5), ["high-protein", "lunchbox"])
R("tofu-tikka", "Tofu tikka", "Firm tofu in tandoori marinade: a plant-protein take on tikka.", [L, D, S], "VEGAN", "STARTER", 2, 25, 14, 220, 18, 9, 13,
  "300 g firm tofu|tofu; 3 tbsp thick coconut or soy curd|plant_curd; 1 tsp ginger-garlic paste|ginger_garlic; 1 tsp kashmiri chilli, garam masala|spices; 1 tsp oil|oil; salt|salt; lemon|lemon|o",
  ["Press the tofu for 15 minutes, then cube. [[15]]", "Coat in curd, ginger-garlic, spices, oil and salt.", "Air fry in one layer, shaking halfway. [[14]]", "Finish with lemon."],
  (200, 14, False, True, 7), ["high-protein"])
R("rajma-kabab", "Rajma kabab", "Kidney bean patties with onion and spices.", [S, D], "VEGAN", "STARTER", 3, 20, 14, 200, 9, 30, 5,
  "1.5 cups boiled rajma|rajma; 1 onion|onion; 2 tbsp poha|poha; 1 tsp ginger-garlic paste|ginger_garlic; 1 tsp cumin, garam masala, chilli|spices; coriander|coriander|o; 1 tsp oil|oil; salt|salt",
  ["Mash rajma coarsely with onion, poha, ginger-garlic, spices and salt.", "Shape 9 patties and chill. [[10]]", "Brush with oil and air fry, flipping halfway. [[14]]"],
  (190, 14, False, True, 7), ["high-fibre"])
R("dahi-kabab", "Dahi kabab", "Melt-in-the-mouth hung-curd kababs with a crisp crust.", [S], "VEG", "STARTER", 3, 25, 12, 210, 9, 18, 11,
  "1.5 cups hung curd|curd; 60 g paneer|paneer; 3 tbsp roasted besan|besan; 1 green chilli|green_chilli|o; 1/2 tsp cardamom, white pepper|spices; breadcrumbs|breadcrumbs; 1 tsp oil|oil; salt|salt",
  ["Mix hung curd, grated paneer, besan, chilli, spices and salt into a soft dough.", "Shape 9 patties, coat in breadcrumbs and chill. [[15]]", "Spray with oil and air fry, flipping gently halfway. [[12]]"],
  (190, 12, False, True, 6), ["party"])
R("masala-makhana", "Masala makhana", "Crunchy fox nuts with ghee, pepper and chaat masala.", [S], "VEG", "SNACK", 2, 2, 8, 130, 4, 20, 4,
  "2 cups makhana|makhana; 1 tsp ghee|ghee; 1/2 tsp chaat masala, pepper, turmeric|spices; salt|salt",
  ["Toss makhana with melted ghee, spices and salt.", "Air fry, shaking every 2 minutes, until crisp. [[8]]"],
  (160, 8, False, False, 4), ["low-cal", "fasting"])
R("masala-peanuts", "Masala peanuts", "Besan-coated peanuts, crunchy without deep frying.", [S], "VEGAN", "SNACK", 4, 5, 12, 210, 9, 9, 15,
  "1 cup raw peanuts|peanut; 3 tbsp besan|besan; 1 tbsp rice flour|rice_flour|o; 1 tsp chilli, chaat masala|spices; 1 tsp oil|oil; salt|salt",
  ["Sprinkle peanuts with a little water, then toss with besan, rice flour, spices and salt.", "Spray with oil and air fry, shaking every 4 minutes. [[12]]", "Cool fully to crisp."],
  (170, 12, False, False, 6), ["high-protein"])
R("achari-aloo", "Achari baby potatoes", "Baby potatoes with pickling spices and mustard oil.", [L, D], "VEGAN", "SIDE", 3, 10, 18, 160, 3, 27, 5,
  "500 g baby potatoes|potato; 1 tbsp mustard oil|oil; 1 tsp fennel, kalonji, mustard, methi seeds|spices; 1 tsp amchur, chilli|spices; salt|salt",
  ["Parboil baby potatoes, halve and dry.", "Toss with mustard oil, crushed seeds, amchur, chilli and salt.", "Air fry, shaking halfway, until crisp. [[18]]"],
  (200, 18, False, True, 9), ["side"])
R("paneer-kulcha", "Stuffed paneer kulcha", "Soft stuffed flatbread baked in the air fryer, no tandoor needed.", [L, D, B], "VEG", "BREAD", 2, 30, 8, 380, 17, 48, 13,
  "1 cup maida or atta|atta; 3 tbsp curd|curd; 1/4 tsp baking soda|baking_soda; 100 g paneer|paneer; 1 onion|onion|o; coriander|coriander|o; 1 tsp ajwain, chilli|spices; 1 tsp butter|butter; salt|salt",
  ["Knead flour, curd, baking soda and salt into a soft dough. Rest. [[20]]", "Mix crumbled paneer, onion, coriander, spices and salt.", "Stuff dough balls, roll into 15 cm discs and brush with water.", "Air fry until puffed and spotty, flipping halfway. [[8]]", "Brush with butter."],
  (200, 8, True, True, 4), [])
R("veg-cutlet", "Mixed veg cutlet", "Carrot, beans and potato cutlets in a crisp crumb.", [S, B], "VEGAN", "SNACK", 3, 20, 14, 190, 5, 30, 5,
  "2 boiled potatoes|potato; 1 cup grated carrot, beans, peas|carrot; 1 tsp ginger-garlic paste|ginger_garlic; 1 tsp garam masala, chaat masala|spices; breadcrumbs|breadcrumbs; 1 tsp oil|oil; salt|salt",
  ["Steam the vegetables until just soft and squeeze dry.", "Mash with potatoes, ginger-garlic, spices and salt; shape 9 cutlets.", "Coat in breadcrumbs, spray with oil and air fry, flipping halfway. [[14]]"],
  (190, 14, False, True, 7), ["kids"])
R("paneer-pakora", "Paneer pakora", "Paneer slices with green chutney in a besan coat.", [S], "VEG", "SNACK", 2, 15, 10, 330, 18, 14, 22,
  "200 g paneer|paneer; 2 tbsp green chutney|mint|o; 4 tbsp besan|besan; 1 tbsp rice flour|rice_flour|o; 1/2 tsp ajwain, chilli|spices; 2 tsp oil|oil; salt|salt",
  ["Slice paneer 1 cm thick and sandwich pairs with chutney.", "Make a thick besan batter with rice flour, spices and salt.", "Dip, place on a greased tray and spray with oil.", "Air fry, flipping halfway. [[10]]"],
  (190, 10, True, True, 5), ["high-protein", "monsoon"])
R("methi-mathri", "Baked methi mathri", "Flaky wheat crackers with kasuri methi, perfect with chai.", [S], "VEG", "SNACK", 6, 25, 14, 150, 3, 19, 7,
  "1 cup atta|atta; 2 tbsp kasuri methi|methi; 2 tbsp ghee|ghee; 1/2 tsp ajwain, pepper|spices; salt|salt",
  ["Rub ghee into flour, methi, ajwain, pepper and salt; knead stiff. Rest. [[15]]", "Roll thin, cut rounds and prick with a fork.", "Air fry in batches, flipping halfway, until golden. [[14]]", "Cool and store airtight."],
  (160, 14, True, True, 7), ["meal-prep"])
R("palak-corn-bites", "Palak corn bites", "Spinach, corn and cheese bites for evenings.", [S], "VEG", "SNACK", 3, 20, 12, 200, 9, 22, 9,
  "1 cup blanched spinach|spinach; 1/2 cup sweet corn|corn; 1 boiled potato|potato; 40 g cheese or paneer|paneer; 2 tbsp breadcrumbs|breadcrumbs; 1 green chilli|green_chilli|o; 1/2 tsp oregano, chilli flakes|spices; 1 tsp oil|oil; salt|salt",
  ["Squeeze spinach dry and chop.", "Mash with corn, potato, cheese, chilli, spices, breadcrumbs and salt.", "Roll 12 balls, spray with oil and air fry, shaking halfway. [[12]]"],
  (190, 12, False, True, 6), ["kids"])
R("tandoori-broccoli", "Tandoori broccoli", "Restaurant-style malai broccoli at home.", [L, D], "VEG", "SIDE", 2, 15, 10, 150, 8, 11, 9,
  "1 head broccoli|broccoli; 3 tbsp curd|curd; 1 tbsp cream or cashew paste|cream|o; 1 tsp ginger-garlic paste|ginger_garlic; 1/2 tsp white pepper, garam masala|spices; 1 tsp oil|oil; salt|salt",
  ["Cut broccoli into florets and blanch for 1 minute.", "Coat in curd, cream, ginger-garlic, spices, oil and salt. [[10]]", "Air fry until the tips char. [[10]]"],
  (190, 10, False, True, 5), ["low-cal"])
R("masala-vada", "Masala vada", "South Indian chana dal vada, crisp outside and soft inside.", [S, B], "VEGAN", "SNACK", 3, 15, 14, 210, 10, 28, 6,
  "1 cup chana dal, soaked 3 h|chana_dal; 1 onion|onion; 1 green chilli|green_chilli|o; curry leaves|curry_leaves|o; 1 tsp fennel, ginger|spices; 2 tsp oil|oil; salt|salt",
  ["Grind soaked dal coarsely with no water.", "Mix in onion, chilli, curry leaves, fennel, ginger and salt.", "Shape flat discs, brush with oil and air fry, flipping halfway. [[14]]"],
  (190, 14, False, True, 7), ["high-protein"])
R("moong-pakora", "Moong dal pakora", "Fluffy moong dal fritters for rainy days.", [S], "VEGAN", "SNACK", 3, 15, 12, 180, 9, 24, 5,
  "1 cup moong dal, soaked 2 h|moong_dal; 1 green chilli|green_chilli|o; 1 tsp ginger|ginger_garlic; 1/2 tsp cumin, hing|spices; 2 tsp oil|oil; salt|salt",
  ["Grind the dal to a thick, fluffy batter with chilli and ginger.", "Add cumin, hing and salt and whisk for a minute to aerate.", "Spoon onto a greased tray, spray with oil and air fry, flipping halfway. [[12]]"],
  (190, 12, True, True, 6), ["monsoon"])
R("paneer-65", "Paneer 65", "Spicy, curry-leaf-tempered paneer bites.", [S, D], "VEG", "STARTER", 2, 20, 10, 320, 19, 12, 22,
  "200 g paneer|paneer; 2 tbsp curd|curd; 1 tbsp cornflour|cornflour; 1 tsp ginger-garlic paste|ginger_garlic; 1 tsp kashmiri chilli, pepper|spices; curry leaves|curry_leaves|o; 1 tsp oil|oil; salt|salt",
  ["Coat paneer cubes with curd, cornflour, ginger-garlic, spices and salt. [[15]]", "Spray with oil and air fry, shaking halfway. [[10]]", "Toss with curry leaves crisped in a few drops of oil."],
  (200, 10, False, True, 5), ["high-protein"])
R("gobi-manchurian", "Gobi manchurian (dry)", "Indo-Chinese cauliflower tossed in a glossy chilli-garlic sauce.", [L, D, S], "VEGAN", "STARTER", 2, 20, 15, 210, 6, 30, 7,
  "1 small cauliflower|cauliflower; 3 tbsp cornflour|cornflour; 2 tbsp maida|atta; 1 tbsp soy sauce|soy_sauce; 1 tbsp chilli sauce|chilli_sauce|o; 4 garlic cloves|ginger_garlic; spring onion|spring_onion|o; 1 tsp oil|oil; salt|salt",
  ["Coat florets in a thick cornflour-maida batter.", "Spray with oil and air fry, shaking halfway. [[15]]", "Sauté garlic in a teaspoon of oil, add sauces and a splash of water.", "Toss the florets through and top with spring onion."],
  (190, 15, False, True, 8), ["party"])
R("chilli-paneer", "Chilli paneer (dry)", "Air-crisped paneer and peppers in a soy-chilli toss.", [L, D], "VEG", "MAIN", 2, 15, 10, 340, 19, 16, 22,
  "200 g paneer|paneer; 1 capsicum|capsicum; 1 onion|onion; 2 tbsp cornflour|cornflour; 1 tbsp soy sauce|soy_sauce; 1 tbsp chilli sauce|chilli_sauce|o; 4 garlic cloves|ginger_garlic; 1 tsp oil|oil; salt|salt",
  ["Toss paneer cubes in cornflour and salt.", "Air fry paneer with capsicum and onion chunks, shaking halfway. [[10]]", "Sauté garlic, add sauces and a splash of water, then toss everything together."],
  (200, 10, False, True, 5), ["high-protein"])
R("kurkure-momos", "Kurkure veg momos", "Cabbage-carrot momos air-crisped instead of steamed.", [S, D], "VEGAN", "SNACK", 3, 35, 12, 220, 6, 38, 4,
  "1 cup maida or atta|atta; 2 cups cabbage, carrot, onion|cabbage; 1 tsp ginger-garlic paste|ginger_garlic; 1 tsp soy sauce|soy_sauce; 1/2 tsp pepper|spices; 1 tsp oil|oil; salt|salt",
  ["Knead a firm dough and rest. [[15]]", "Sauté the vegetables with ginger-garlic, soy, pepper and salt until dry.", "Roll thin circles, fill and pleat into momos.", "Brush with oil and air fry, turning halfway, until golden. [[12]]"],
  (190, 12, False, True, 6), [])
R("kele-chips", "Masala raw banana chips", "Thin raw-banana chips with pepper and salt.", [S], "VEGAN", "SNACK", 2, 10, 16, 150, 1, 30, 3,
  "2 raw bananas|raw_banana; 1 tsp coconut oil|oil; 1/2 tsp pepper, turmeric|spices; salt|salt",
  ["Peel and slice bananas very thin; soak in turmeric-salt water for 5 minutes.", "Pat dry, toss with oil and pepper.", "Air fry in a single layer, shaking every 4 minutes. [[16]]"],
  (170, 16, False, False, 8), ["fasting"])
R("sabudana-vada", "Sabudana vada", "Fasting favourite: sago, potato and peanut patties.", [S, B], "VEG", "SNACK", 3, 15, 15, 230, 4, 36, 8,
  "1 cup sabudana, soaked overnight|sabudana; 2 boiled potatoes|potato; 1/3 cup roasted peanuts, crushed|peanut; 1 green chilli|green_chilli|o; 1 tsp cumin|spices; 2 tsp ghee|ghee; rock salt|salt",
  ["Drain the sabudana well.", "Mix with potatoes, peanuts, chilli, cumin and rock salt.", "Shape 9 flat vadas, brush with ghee and air fry, flipping halfway. [[15]]"],
  (190, 15, False, True, 8), ["fasting"])
R("besan-chilla-rolls", "Besan veggie roll-ups", "Besan pancake rolled with paneer and crisped in the air fryer.", [B, L], "VEG", "BREAKFAST", 2, 15, 8, 300, 17, 26, 14,
  "1 cup besan|besan; 1 onion|onion|o; 1 tomato|tomato|o; 80 g paneer|paneer; 1/2 tsp ajwain, turmeric, chilli|spices; 1 tsp oil|oil; salt|salt",
  ["Whisk besan, water, spices and salt into a pouring batter with onion and tomato.", "Pour into a greased air-fryer pan in a thin layer and cook. [[5]]", "Top with crumbled paneer, roll up, spray with oil and crisp. [[3]]"],
  (180, 8, True, True, None), ["high-protein", "gluten-free"])
R("rava-idli-cups", "Rava idli cups", "Semolina idlis baked in silicone cups, ready in 15 minutes.", [B], "VEG", "BREAKFAST", 3, 20, 12, 170, 6, 28, 4,
  "1 cup rava|rava; 3/4 cup curd|curd; 1/2 tsp eno|baking_soda; 1 tsp mustard seeds, curry leaves|spices; 1/2 grated carrot|carrot|o; 1 tsp oil|oil; salt|salt",
  ["Mix rava, curd and salt into a thick batter. Rest. [[15]]", "Temper mustard and curry leaves; stir in with carrot.", "Fold in eno, fill greased cups two-thirds full.", "Cover with foil and air fry until set. [[12]]"],
  (160, 12, False, True, None), ["meal-prep"])

# ---------------- Egg ----------------
R("egg-bhurji-muffins", "Egg bhurji muffins", "Masala scrambled-egg cups: grab-and-go protein.", [B, S], "EGG", "BREAKFAST", 2, 10, 12, 210, 16, 5, 14,
  "4 eggs|egg; 1 onion|onion; 1 tomato|tomato|o; 1 green chilli|green_chilli|o; coriander|coriander|o; 1/4 tsp turmeric, chilli, garam masala|spices; 1/2 tsp oil|oil; salt|salt",
  ["Whisk eggs with chopped onion, tomato, chilli, coriander, spices and salt.", "Pour into 6 greased silicone cups.", "Air fry until puffed and set. [[12]]"],
  (160, 12, False, True, None), ["high-protein", "meal-prep", "keto"])
R("tandoori-anda", "Tandoori anda", "Boiled eggs charred in tandoori masala.", [S, D], "EGG", "STARTER", 2, 15, 8, 190, 14, 4, 13,
  "4 boiled eggs|egg; 2 tbsp curd|curd; 1 tsp ginger-garlic paste|ginger_garlic; 1 tsp kashmiri chilli, garam masala, chaat masala|spices; 1/2 tsp oil|oil; salt|salt",
  ["Score the boiled eggs lightly.", "Coat in curd, ginger-garlic, spices, oil and salt.", "Air fry until the coat chars. [[8]]"],
  (200, 8, False, True, 4), ["high-protein", "keto"])
R("anda-kathi-roll", "Egg kathi roll", "Kolkata-style egg-coated paratha with crisp onions.", [B, L, D], "EGG", "MAIN", 2, 15, 8, 390, 17, 40, 18,
  "2 whole-wheat rotis|roti; 3 eggs|egg; 1 onion|onion; 1 green chilli|green_chilli|o; chaat masala|spices; lemon|lemon|o; ketchup or chutney|mint|o; 1 tsp oil|oil; salt|salt",
  ["Whisk eggs with chilli and salt; pour thin into a greased air-fryer pan and lay a roti on top. [[4]]", "Flip so the egg side is up and crisp. [[2]]", "Fill with onions, chaat masala, lemon and chutney; roll tight."],
  (190, 6, True, True, 4), ["high-protein", "lunchbox"])
R("masala-omelette-pocket", "Masala omelette sandwich", "Wholewheat bread toasted with a spiced omelette inside.", [B], "EGG", "BREAKFAST", 1, 5, 9, 320, 18, 30, 14,
  "2 slices wholewheat bread|bread; 2 eggs|egg; 1 onion|onion|o; 1 green chilli|green_chilli|o; pinch turmeric, pepper|spices; 1/2 tsp butter|butter; salt|salt",
  ["Whisk eggs with onion, chilli, spices and salt; cook in a greased pan in the air fryer. [[5]]", "Fold into the bread, butter the outside and toast. [[4]]"],
  (180, 9, True, True, None), ["high-protein"])

# ---------------- Chicken / fish / meat ----------------
R("tandoori-chicken", "Tandoori chicken", "Bone-in chicken legs with the classic red marinade.", [L, D], "NONVEG", "MAIN", 2, 10, 22, 330, 38, 6, 17,
  "500 g chicken legs, skinless|chicken; 1/2 cup thick curd|curd; 1 tbsp ginger-garlic paste|ginger_garlic; 2 tsp kashmiri chilli, tandoori masala|spices; lemon|lemon; 1 tsp mustard oil|oil; salt|salt",
  ["Slash the chicken deeply; rub with lemon, chilli and salt. [[15]]", "Coat in curd, ginger-garlic, tandoori masala and oil; marinate (overnight is best). [[60]]", "Air fry, turning halfway, until 74 °C inside. [[22]]", "Rest 5 minutes and serve with onion rings."],
  (200, 22, False, True, 11), ["high-protein", "keto"])
R("chicken-tikka", "Chicken tikka", "Boneless thigh tikka with charred edges.", [L, D, S], "NONVEG", "STARTER", 2, 15, 12, 300, 36, 5, 15,
  "400 g boneless chicken thigh|chicken; 1/2 cup thick curd|curd; 1 tbsp ginger-garlic paste|ginger_garlic; 1 tbsp besan|besan|o; 2 tsp kashmiri chilli, garam masala, kasuri methi|spices; lemon|lemon; 1 tsp oil|oil; salt|salt",
  ["Cube chicken, rub with lemon and salt.", "Coat in curd, besan, ginger-garlic, spices and oil. [[30]]", "Skewer or lay on the tray; air fry, turning halfway. [[12]]"],
  (200, 12, True, True, 6), ["high-protein", "meal-prep"])
R("chicken-seekh", "Chicken seekh kabab", "Minced chicken kababs with herbs, no skewers needed.", [L, D, S], "NONVEG", "STARTER", 2, 15, 12, 280, 34, 6, 13,
  "400 g chicken mince|chicken_mince; 1 onion, finely grated and squeezed|onion; 1 tbsp ginger-garlic paste|ginger_garlic; 1 green chilli|green_chilli|o; mint, coriander|coriander|o; 1 tsp garam masala, chilli, cumin|spices; 1 tsp oil|oil; salt|salt",
  ["Knead mince with onion, ginger-garlic, herbs, spices and salt for 2 minutes. Chill. [[15]]", "Shape long kababs with wet hands.", "Brush with oil and air fry, turning halfway. [[12]]"],
  (200, 12, False, True, 6), ["high-protein"])
R("chicken-65", "Chicken 65", "Curry-leaf chicken bites with a spicy coat.", [S, D], "NONVEG", "STARTER", 2, 15, 14, 300, 34, 10, 13,
  "400 g boneless chicken|chicken; 2 tbsp curd|curd; 2 tbsp cornflour|cornflour; 1 tbsp ginger-garlic paste|ginger_garlic; 2 tsp kashmiri chilli, pepper|spices; curry leaves|curry_leaves|o; 1 tsp oil|oil; salt|salt",
  ["Marinate chicken pieces with curd, cornflour, ginger-garlic, spices and salt. [[20]]", "Spray with oil and air fry, shaking halfway. [[14]]", "Toss with crisped curry leaves and green chilli."],
  (200, 14, False, True, 7), ["high-protein"])
R("malai-tikka", "Malai chicken tikka", "Mild, creamy cashew-and-curd chicken tikka.", [L, D], "NONVEG", "STARTER", 2, 15, 12, 350, 37, 6, 20,
  "400 g boneless chicken|chicken; 1/3 cup thick curd|curd; 2 tbsp cashew paste or cream|cream; 1 tbsp ginger-garlic paste|ginger_garlic; 1/2 tsp white pepper, cardamom|spices; 2 tbsp grated cheese|cheese|o; salt|salt",
  ["Rub chicken with ginger-garlic and salt. [[10]]", "Coat in curd, cashew paste, cheese and spices. [[30]]", "Air fry, turning halfway, until lightly golden. [[12]]"],
  (190, 12, True, True, 6), ["high-protein"])
R("amritsari-fish", "Amritsari fish", "Ajwain-spiced besan-coated fish fingers.", [L, D, S], "NONVEG", "STARTER", 2, 15, 10, 260, 30, 12, 10,
  "400 g firm white fish|fish; 3 tbsp besan|besan; 1 tbsp rice flour|rice_flour|o; 1 tbsp ginger-garlic paste|ginger_garlic; 1 tsp ajwain, chilli, chaat masala|spices; lemon|lemon; 1 tsp oil|oil; salt|salt",
  ["Cut fish into fingers; rub with lemon and salt. [[10]]", "Coat in besan, rice flour, ginger-garlic, ajwain and chilli with a splash of water.", "Spray with oil and air fry, flipping halfway. [[10]]", "Finish with chaat masala."],
  (200, 10, True, True, 5), ["high-protein", "omega-3"])
R("fish-tikka", "Fish tikka", "Chunky fish in a mustard-curd marinade.", [L, D], "NONVEG", "STARTER", 2, 15, 10, 240, 31, 5, 10,
  "400 g firm fish (basa, surmai)|fish; 1/3 cup curd|curd; 1 tsp mustard oil|oil; 1 tbsp ginger-garlic paste|ginger_garlic; 1 tsp kashmiri chilli, ajwain, garam masala|spices; lemon|lemon; salt|salt",
  ["Cube fish and coat in curd, mustard oil, ginger-garlic, spices, lemon and salt. [[20]]", "Air fry, turning gently halfway. [[10]]"],
  (200, 10, True, True, 5), ["high-protein", "omega-3", "keto"])
R("tandoori-prawns", "Tandoori prawns", "Quick, juicy prawns in 8 minutes.", [L, D, S], "NONVEG", "STARTER", 2, 15, 8, 190, 30, 4, 6,
  "300 g prawns, cleaned|prawns; 3 tbsp curd|curd; 1 tsp ginger-garlic paste|ginger_garlic; 1 tsp kashmiri chilli, garam masala|spices; lemon|lemon; 1 tsp oil|oil; salt|salt",
  ["Marinate prawns with curd, ginger-garlic, spices, lemon, oil and salt. [[15]]", "Air fry, shaking halfway, until pink and curled. [[8]]"],
  (200, 8, False, True, 4), ["high-protein", "low-cal"])
R("keema-shimla-mirch", "Keema stuffed capsicum", "Capsicums filled with spiced chicken keema.", [L, D], "NONVEG", "MAIN", 2, 20, 15, 320, 33, 12, 15,
  "2 large capsicums|capsicum; 300 g chicken mince|chicken_mince; 1 onion|onion; 1 tomato|tomato; 1 tsp ginger-garlic paste|ginger_garlic; 1 tsp garam masala, chilli, turmeric|spices; 1 tsp oil|oil; salt|salt",
  ["Cook the keema with onion, tomato, ginger-garlic, spices and salt until dry.", "Hollow the capsicums and stuff with keema.", "Rub with oil and air fry until blistered. [[15]]"],
  (180, 15, False, True, None), ["high-protein"])
R("chilli-chicken", "Chilli chicken (dry)", "Indo-Chinese favourite with air-crisped chicken.", [L, D], "NONVEG", "MAIN", 2, 20, 14, 330, 35, 14, 14,
  "400 g boneless chicken|chicken; 2 tbsp cornflour|cornflour; 1 egg white|egg|o; 1 capsicum|capsicum; 1 onion|onion; 1 tbsp soy sauce|soy_sauce; 1 tbsp chilli sauce|chilli_sauce|o; 4 garlic cloves|ginger_garlic; 1 tsp oil|oil; salt|salt",
  ["Coat chicken with egg white, cornflour, soy and salt. [[15]]", "Air fry, shaking halfway. [[12]]", "Air fry the capsicum and onion for 2 minutes. [[2]]", "Toss everything in garlic, soy and chilli sauce."],
  (200, 14, False, True, 6), ["high-protein"])
R("tandoori-drumsticks", "Spicy drumsticks", "Kid-friendly chicken drumsticks with a crisp skin.", [D], "NONVEG", "MAIN", 2, 10, 24, 360, 34, 4, 22,
  "6 chicken drumsticks|chicken; 3 tbsp curd|curd; 1 tbsp ginger-garlic paste|ginger_garlic; 2 tsp chilli, tandoori masala|spices; lemon|lemon; 1 tsp oil|oil; salt|salt",
  ["Slash the drumsticks and marinate with everything. [[30]]", "Air fry, turning halfway, until 74 °C at the bone. [[24]]"],
  (190, 24, False, True, 12), ["high-protein"])
R("mutton-seekh", "Mutton seekh kabab", "Rich lamb kababs with garam masala and mint.", [D], "NONVEG", "STARTER", 2, 15, 14, 380, 30, 5, 27,
  "400 g mutton mince|mutton_mince; 1 onion, grated and squeezed|onion; 1 tbsp ginger-garlic paste|ginger_garlic; mint|mint|o; 1 tsp garam masala, chilli|spices; salt|salt",
  ["Knead mince with onion, ginger-garlic, mint, spices and salt; chill. [[20]]", "Shape kababs and air fry, turning halfway. [[14]]"],
  (200, 14, False, True, 7), ["high-protein"])
R("shami-kabab", "Chicken shami kabab", "Chicken and chana dal kababs that freeze well.", [S, D], "NONVEG", "STARTER", 4, 30, 12, 240, 26, 14, 8,
  "400 g boneless chicken|chicken; 1/3 cup chana dal|chana_dal; 1 onion|onion; 1 tbsp ginger-garlic paste|ginger_garlic; 1 tsp whole garam masala, chilli|spices; 1 egg|egg|o; 1 tsp oil|oil; salt|salt",
  ["Pressure-cook chicken, dal, onion, ginger-garlic and spices with little water until dry.", "Grind with the egg and salt into a smooth mix.", "Shape 12 patties, brush with oil and air fry, flipping halfway. [[12]]"],
  (190, 12, False, True, 6), ["high-protein", "meal-prep"])
R("pepper-chicken", "Pepper chicken", "Chettinad-style black-pepper chicken, dry and fiery.", [L, D], "NONVEG", "MAIN", 2, 15, 14, 310, 36, 6, 15,
  "400 g boneless chicken|chicken; 1 tbsp ginger-garlic paste|ginger_garlic; 2 tsp crushed black pepper, fennel|spices; curry leaves|curry_leaves|o; lemon|lemon; 1 tsp oil|oil; salt|salt",
  ["Marinate chicken with pepper, fennel, ginger-garlic, lemon, oil and salt. [[20]]", "Air fry with curry leaves, shaking halfway. [[14]]"],
  (200, 14, False, True, 7), ["high-protein", "keto"])
R("butter-chicken-lite", "Butter chicken (lite)", "Air-fryer tikka finished in a light tomato-cashew makhani.", [L, D], "NONVEG", "CURRY", 3, 20, 12, 380, 34, 14, 21,
  "450 g boneless chicken|chicken; 1/2 cup curd|curd; 1 tbsp ginger-garlic paste|ginger_garlic; 3 tomatoes|tomato; 10 cashews|cashew; 1 tbsp butter|butter; 2 tsp kashmiri chilli, garam masala, kasuri methi|spices; salt|salt",
  ["Marinate chicken in curd, ginger-garlic, chilli and salt. [[30]]", "Air fry the chicken until charred. [[12]]", "Simmer tomatoes and cashews, blend smooth, finish with butter, methi and garam masala.", "Add the tikka and simmer 5 minutes."],
  (200, 12, True, True, 6), ["high-protein"])
R("chicken-kathi-roll", "Chicken kathi roll", "Chicken tikka rolled in roti with onions and chutney.", [L, D], "NONVEG", "MAIN", 2, 20, 12, 430, 34, 40, 15,
  "300 g boneless chicken|chicken; 2 whole-wheat rotis|roti; 3 tbsp curd|curd; 1 tsp tikka masala|spices; 1 onion|onion; mint chutney|mint|o; 1 tsp oil|oil; salt|salt",
  ["Marinate chicken strips with curd, tikka masala, oil and salt. [[20]]", "Air fry, turning halfway. [[12]]", "Roll in warm rotis with onions and chutney."],
  (200, 12, False, True, 6), ["high-protein", "lunchbox"])
R("rava-fish-fry", "Rava fish fry", "Goan-style semolina-crusted fish slices.", [L, D], "NONVEG", "MAIN", 2, 15, 10, 280, 30, 16, 10,
  "4 fish steaks (surmai, pomfret)|fish; 3 tbsp rava|rava; 1 tsp ginger-garlic paste|ginger_garlic; 1 tsp chilli, turmeric|spices; lemon|lemon; 1 tsp oil|oil; salt|salt",
  ["Rub fish with ginger-garlic, spices, lemon and salt. [[15]]", "Press into rava on both sides.", "Spray with oil and air fry, flipping halfway. [[10]]"],
  (200, 10, True, True, 5), ["high-protein", "omega-3"])
R("achari-chicken-tikka", "Achari chicken tikka", "Pickle-spiced chicken with mustard oil tang.", [L, D], "NONVEG", "STARTER", 2, 15, 12, 310, 36, 5, 16,
  "400 g boneless chicken|chicken; 1/3 cup curd|curd; 1 tbsp mustard oil|oil; 1 tsp fennel, kalonji, mustard, methi seeds|spices; 1 tbsp ginger-garlic paste|ginger_garlic; lemon|lemon; salt|salt",
  ["Coarsely crush the seeds.", "Coat chicken in curd, mustard oil, seeds, ginger-garlic, lemon and salt. [[30]]", "Air fry, turning halfway. [[12]]"],
  (200, 12, True, True, 6), ["high-protein"])
R("egg-keema-scotch", "Desi scotch eggs", "Boiled eggs wrapped in spiced chicken keema.", [S, D], "NONVEG", "STARTER", 2, 25, 15, 360, 36, 6, 21,
  "4 boiled eggs|egg; 250 g chicken mince|chicken_mince; 1 tsp ginger-garlic paste|ginger_garlic; 1 tsp garam masala, chilli|spices; coriander|coriander|o; breadcrumbs|breadcrumbs; 1 tsp oil|oil; salt|salt",
  ["Season the mince with ginger-garlic, spices, coriander and salt.", "Wrap each egg evenly in mince and roll in breadcrumbs.", "Spray with oil and air fry, turning halfway. [[15]]"],
  (190, 15, False, True, 8), ["high-protein"])

# ---------------- Sweet ----------------
R("jaggery-banana-cake", "Atta banana jaggery cake", "Eggless wholewheat cake sweetened with banana and jaggery.", [S, B], "VEG", "DESSERT", 6, 15, 25, 210, 4, 36, 6,
  "1 cup atta|atta; 2 ripe bananas|banana; 1/3 cup jaggery|jaggery; 1/2 cup curd|curd; 2 tbsp oil|oil; 1 tsp baking powder, 1/2 tsp soda|baking_soda; 1/2 tsp cardamom|spices; walnuts|walnut|o",
  ["Mash bananas with jaggery, curd and oil.", "Fold in flour, raising agents and cardamom; add walnuts.", "Pour into a lined 15 cm tin, cover with foil and air fry. [[20]]", "Uncover and bake until a skewer comes out clean. [[5]]"],
  (160, 25, False, True, None), ["kids"])
R("spiced-apple", "Cinnamon jaggery apple", "Warm baked apple with oats crumble.", [S], "VEG", "DESSERT", 2, 5, 12, 180, 3, 32, 5,
  "2 apples|apple; 2 tbsp oats|oats; 1 tbsp jaggery|jaggery; 1 tsp ghee|ghee; 1/2 tsp cinnamon|spices; curd to serve|curd|o",
  ["Core the apples and slice in half.", "Mix oats, jaggery, ghee and cinnamon; pile on top.", "Air fry until soft and the crumble is golden. [[12]]"],
  (170, 12, False, True, None), ["low-cal"])
R("coconut-ladoo-baked", "Baked coconut cookies", "Crisp coconut and jaggery cookies, no maida.", [S], "VEG", "DESSERT", 6, 15, 10, 150, 2, 16, 9,
  "1 cup desiccated coconut|coconut; 1/3 cup jaggery powder|jaggery; 3 tbsp atta|atta; 2 tbsp ghee|ghee; 1/2 tsp cardamom|spices",
  ["Mix everything into a crumbly dough that holds when pressed.", "Shape 12 small cookies on a lined tray.", "Air fry until the edges turn golden. [[10]]", "Cool on the tray; they firm up as they cool."],
  (160, 10, True, True, None), ["festival"])

ids = [r["id"] for r in recipes]
assert len(ids) == len(set(ids)), "duplicate ids"
OUT.write_text(json.dumps(recipes, ensure_ascii=False, indent=1), encoding="utf-8")
print(len(recipes), "recipes ->", OUT)
