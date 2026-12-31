#include <nativekt.hpp>
#include <iostream>

namespace tests {

    struct MyInterface : IMyInterface {
        explicit MyInterface() {}
        ~MyInterface() override {
            std::cout << "Destroy MyInterface" << std::endl;
        }

        bool test() override {
            std::cout << "Hello from C++ interface!" << std::endl;
            return true;
        }

        bool test_critical() override {
            return true;
        }

        void pass_interface(std::shared_ptr<IMyInterface> a1) override {
            (void) a1;
        }

        std::shared_ptr<IMyInterface> return_interface() override {
            return std::make_shared<MyInterface>();
        }

        void snake_case() override {
        }
    };

    std::shared_ptr<IMyInterface> IMyInterface::_create() {
        return std::make_shared<MyInterface>();
    }

    std::shared_ptr<IMyInterface> IMyInterface::new_critical(std::int32_t a1) {
        (void)a1;
        return std::make_shared<MyInterface>();
    }
}
