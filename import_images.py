
import os
import re
import mysql.connector

# =====================================
# CAU HINH DATABASE
# =====================================

conn = mysql.connector.connect(
    host="localhost",
    user="root",
    password="123456",  # Dien mat khau MySQL neu co
    database="DATN"
)

cursor = conn.cursor()

# Thu muc chua anh
BASE_DIR = (
    r"D:\DATN\DoAnTotNghiep\realnike"
    r"\src\main\resources\static\images\products"
)

EXTENSIONS = (".avif", ".jpg", ".jpeg", ".png", ".webp")


def natural_sort(filename):
    return [
        int(part) if part.isdigit() else part.lower()
        for part in re.split(r"(\d+)", filename)
    ]


try:
    # Lay 14 san pham theo ID
    cursor.execute("""
        SELECT id, name
        FROM product
        ORDER BY id
        LIMIT 14
    """)
    products = cursor.fetchall()

    if len(products) != 14:
        raise Exception(
            f"Can 14 san pham, nhung database hien co {len(products)} san pham."
        )

    total_images = 0

    for index, (product_id, product_name) in enumerate(products, start=1):

        folder = os.path.join(BASE_DIR, f"sp{index}")

        if not os.path.isdir(folder):
            print(f"[BO QUA] Khong tim thay: {folder}")
            continue

        # Lay danh sach anh
        images = [
            f for f in os.listdir(folder)
            if f.lower().endswith(EXTENSIONS)
            and os.path.isfile(os.path.join(folder, f))
        ]

        images.sort(key=natural_sort)

        if not images:
            print(f"[CANH BAO] sp{index} khong co anh")
            continue

        # Lay variant dau tien cua san pham
        cursor.execute("""
            SELECT id
            FROM product_variant
            WHERE product_id = %s
            ORDER BY id
            LIMIT 1
        """, (product_id,))

        variant = cursor.fetchone()

        if not variant:
            print(f"[CANH BAO] {product_name} chua co variant")
            continue

        variant_id = variant[0]

        for position, filename in enumerate(images):

            image_url = (
                f"/images/products/sp{index}/{filename}"
            )

            # Tranh them trung anh
            cursor.execute("""
                SELECT id
                FROM product_image
                WHERE product_variant_id = %s
                  AND image_url = %s
            """, (variant_id, image_url))

            if cursor.fetchone():
                continue

            cursor.execute("""
                INSERT INTO product_image
                (
                    product_variant_id,
                    image_url,
                    is_primary,
                    sort_order
                )
                VALUES (%s, %s, %s, %s)
            """, (
                variant_id,
                image_url,
                position == 0,
                position
            ))

            total_images += 1

        print(
            f"[OK] sp{index}: {product_name} - "
            f"{len(images)} anh"
        )

    conn.commit()

    print("\nHOAN TAT!")
    print(f"So anh moi them: {total_images}")

except Exception as e:
    conn.rollback()
    print("LOI:", e)

finally:
    cursor.close()
    conn.close()
