#!/usr/bin/env python3
"""
Test script for caregiver notification cache functionality
"""

import json
import os
from datetime import datetime

def test_caregiver_cache():
    """Test the caregiver cache functions"""
    
    # Import the functions from app.py
    import sys
    sys.path.append('.')
    from app import load_caregiver_cache, save_caregiver_cache
    
    print("Testing Caregiver Notification Cache...")
    
    # Test 1: Load cache for new caregiver
    print("\n1. Testing new caregiver cache...")
    caregiver_id = "test_caregiver_123"
    cache = load_caregiver_cache(caregiver_id)
    
    print(f"   Caregiver ID: {cache['caregiver_id']}")
    print(f"   Seen notifications: {len(cache['seen_notifications'])}")
    print(f"   Seen emergencies: {len(cache['seen_emergencies'])}")
    
    # Test 2: Add some notifications and save
    print("\n2. Testing cache updates...")
    cache['seen_notifications'].add("task_concept1_task1_child1_completion1")
    cache['seen_notifications'].add("task_concept1_task2_child1_completion2")
    cache['seen_emergencies'].add("emergency_child1_1234567890")
    
    save_caregiver_cache(caregiver_id, cache)
    print(f"   Added 2 task notifications and 1 emergency")
    print(f"   Cache saved to caregiver.json")
    
    # Test 3: Load cache again and verify
    print("\n3. Testing cache persistence...")
    loaded_cache = load_caregiver_cache(caregiver_id)
    
    print(f"   Loaded notifications: {len(loaded_cache['seen_notifications'])}")
    print(f"   Loaded emergencies: {len(loaded_cache['seen_emergencies'])}")
    print(f"   Notifications: {list(loaded_cache['seen_notifications'])}")
    print(f"   Emergencies: {list(loaded_cache['seen_emergencies'])}")
    
    # Test 4: Test different caregiver
    print("\n4. Testing different caregiver...")
    different_caregiver = "different_caregiver_456"
    different_cache = load_caregiver_cache(different_caregiver)
    
    print(f"   Different caregiver ID: {different_cache['caregiver_id']}")
    print(f"   Should be empty - notifications: {len(different_cache['seen_notifications'])}")
    print(f"   Should be empty - emergencies: {len(different_cache['seen_emergencies'])}")
    
    # Test 5: Check file contents
    print("\n5. Checking caregiver.json file...")
    if os.path.exists('caregiver.json'):
        with open('caregiver.json', 'r') as f:
            file_contents = json.load(f)
        print(f"   File caregiver ID: {file_contents['caregiver_id']}")
        print(f"   File last updated: {file_contents['last_updated']}")
        print(f"   File notifications count: {len(file_contents['seen_notifications'])}")
        print(f"   File emergencies count: {len(file_contents['seen_emergencies'])}")
    
    print("\n✅ Cache test completed!")
    
    # Cleanup
    if os.path.exists('caregiver.json'):
        os.remove('caregiver.json')
        print("🧹 Cleaned up test cache file")

if __name__ == "__main__":
    test_caregiver_cache()